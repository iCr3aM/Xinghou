package com.xinghou.core.weatherscene.gl

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.GLES20
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.Surface
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.QualityTier
import com.xinghou.core.weatherscene.clock
import com.xinghou.core.weatherscene.deterministicSceneTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** 页面级会话回调：仅用于首帧就绪与不可恢复错误（Surface 丢失由宿主自行用定格帧兜底）。 */
interface SceneSessionCallbacks {
    fun onReady(tier: QualityTier) {}
    fun onSurfaceAttached() {}
    fun onSurfaceDetached() {}
    fun onSurfaceLost() {}
    fun onError(error: Throwable) {}
}

/**
 * 新气候展示引擎的唯一会话：单线程 + 单 EGL 上下文 + 单窗口 Surface。
 * - 页面滚动/切页/暂停只影响帧调度，不销毁上下文与纹理；
 * - 只有会话 release 时才释放 EGL 与线程；
 * - 启动时按 [tier] 定档，运行期不切换渲染器与质量档。
 */
class SceneSession(
    val tier: QualityTier,
    private val assets: AssetManager,
    initialPlan: FramePlan,
    private val callbacks: SceneSessionCallbacks = object : SceneSessionCallbacks {},
) {
    @Volatile
    private var currentPlan: FramePlan = initialPlan

    @Volatile
    private var paused: Boolean = false

    @Volatile
    private var visible: Boolean = true

    @Volatile
    private var scrollFraction: Float = 0f

    @Volatile
    private var heroFraction: Float = 0.62f

    @Volatile
    var surfaceAttached: Boolean = false
        private set

    @Volatile
    var failed: Boolean = false
        private set

    private val released = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val readyLatch = CountDownLatch(1)
    private var handler: Handler? = null
    private var thread: Thread? = null

    // 以下字段仅 GL 线程访问
    private var egl: SceneEglCore? = null
    private var program: SceneGlProgram? = null
    private var choreographer: Choreographer? = null
    private var frameCallback: Choreographer.FrameCallback? = null
    private var elapsedSeconds: Float = 0f

    /**
     * 相位对齐偏移：切换目的地时把活动帧相位重置到 [deterministicSceneTime] 桶相位，
     * 使停稳揭示瞬间的 GL 活动帧与预取定格帧同源同相，消除淡出揭示时的内容跳变。
     * 仅在 bodyId 变化时重置；同一天体的小幅 plan 更新（天气跨档）保持时间连续。
     */
    private var phaseBaseSeconds: Float = 0f
    private var lastFrameNanos: Long = 0L
    private var fallbackWidth: Int = 0
    private var fallbackHeight: Int = 0
    private var contextReady: Boolean = false
    private var attached: Boolean = false

    // Surface 自愈：swapBuffers 失败/首帧绘制失败后用最近一次 Surface 有限次重挂，
    // 否则一次瞬时 GPU 争用就会让会话永久停留在静态回退图上（定格帧/前景雨全部静止）。
    @Volatile
    private var lastSurface: Surface? = null

    @Volatile
    private var lastSurfaceWidth: Int = 0

    @Volatile
    private var lastSurfaceHeight: Int = 0
    private val surfaceRetryAttempts = AtomicInteger(0)

    init {
        if (tier.usesGl) {
            val t = Thread({ runLoop() }, "xinghou-weatherscene")
            thread = t
            t.start()
            readyLatch.await(2, TimeUnit.SECONDS)
        }
    }

    fun setPlan(plan: FramePlan) {
        if (currentPlan == plan) return
        val bodyChanged = currentPlan.bodyId != plan.bodyId
        currentPlan = plan
        post {
            if (bodyChanged) {
                phaseBaseSeconds = deterministicSceneTime(plan.bodyId, clock()) - elapsedSeconds
            }
            if (attached && (paused || !visible || !tier.animated)) drawFrame()
        }
    }

    fun setPaused(value: Boolean) {
        if (paused == value) return
        paused = value
        post {
            if (released.get()) return@post
            if (value) {
                removeFrameCallback()
                if (attached) drawFrame()
            } else {
                lastFrameNanos = 0L
                if (attached && visible) scheduleNextFrame()
            }
        }
    }

    fun setVisible(value: Boolean) {
        if (visible == value) return
        visible = value
        post {
            if (released.get() || failed) return@post
            if (value) {
                lastFrameNanos = 0L
                if (attached && !paused) scheduleNextFrame()
            } else {
                removeFrameCallback()
                // 滚动出 Hero 后必须补画一次最新 viewport 的最终帧，否则残留旧云带（图 3 残影）。
                if (attached && !paused) {
                    if (!drawFrame()) handleSurfaceLostDuringDraw()
                }
            }
        }
    }

    fun setViewport(scrollFraction: Float, heroFraction: Float) {
        val clampedHero = heroFraction.coerceIn(0.05f, 1f)
        val clampedScroll = scrollFraction.coerceAtLeast(0f)
        if (this.heroFraction == clampedHero && this.scrollFraction == clampedScroll) return
        this.heroFraction = clampedHero
        this.scrollFraction = clampedScroll
        post { if (attached && !failed && !released.get() && (paused || !visible)) drawFrame() }
    }

    fun attachSurface(surface: Surface, width: Int, height: Int, plan: FramePlan? = null) {
        if (released.get() || failed || !tier.usesGl) return
        if (plan != null) currentPlan = plan
        lastSurface = surface
        lastSurfaceWidth = width
        lastSurfaceHeight = height
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        post {
            if (plan != null) currentPlan = plan
            onAttach(surface, w, h)
        }
    }

    fun detachSurface() {
        post { onDetach() }
    }

    /**
     * 离屏渲染指定 [plan] 的定格帧（卡片预览/转场/横滑跟手背景），不要求窗口 Surface 处于附着状态；
     * 通过 pbuffer 保持 EGL 上下文可用，不破坏当前窗口帧。
     */
    fun requestSnapshotFor(
        plan: FramePlan,
        width: Int,
        height: Int,
        heroFraction: Float,
        opaque: Boolean = false,
        timeSeconds: Float? = null,
        callback: (Bitmap?) -> Unit,
    ) {
        if (!tier.usesGl || released.get() || failed || width <= 0 || height <= 0) {
            mainHandler.post { callback(null) }
            return
        }
        post {
            if (released.get() || failed) {
                mainHandler.post { callback(null) }
                return@post
            }
            val core = egl
            val prog = program
            if (!contextReady || core == null || prog == null || !core.makeCurrent()) {
                mainHandler.post { callback(null) }
                return@post
            }
            val bitmap = try {
                prog.renderSnapshot(
                    plan = plan,
                    width = width.coerceAtMost(MAX_SNAPSHOT_WIDTH),
                    height = height.coerceAtMost(MAX_SNAPSHOT_HEIGHT),
                    heroFraction = heroFraction.coerceIn(0.05f, 1f),
                    opaque = opaque,
                    timeSeconds = timeSeconds ?: (elapsedSeconds + phaseBaseSeconds),
                )
            } catch (t: Throwable) {
                WeatherSceneLog.error(tier, "snapshot render failed: ${t.javaClass.simpleName}: ${t.message}")
                null
            }
            mainHandler.post { callback(bitmap) }
        }
    }

    /** 读取当前帧为位图（转场定格用），在 GL 线程读像素后主线程回调；无表面时返回 null。 */
    fun requestSnapshot(callback: (Bitmap?) -> Unit) {
        if (!tier.usesGl || released.get() || failed) {
            mainHandler.post { callback(null) }
            return
        }
        post {
            if (released.get() || failed) {
                mainHandler.post { callback(null) }
                return@post
            }
            val bitmap = try {
                drawSnapshot()
            } catch (t: Throwable) {
                WeatherSceneLog.error(tier, "snapshot failed: ${t.javaClass.simpleName}: ${t.message}")
                null
            }
            mainHandler.post { callback(bitmap) }
        }
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        val h = synchronized(lock) { handler }
        val t = synchronized(lock) { thread }
        if (h != null) {
            h.post {
                cleanupGl()
                Looper.myLooper()?.quitSafely()
            }
            if (t != null && Thread.currentThread() != t) {
                runCatching { t.join(JOIN_TIMEOUT_MS) }
            }
        }
    }

    private fun post(block: () -> Unit) {
        if (released.get()) return
        val h = synchronized(lock) { handler }
        if (h != null) h.post(block)
    }

    private fun runLoop() {
        Looper.prepare()
        val looper = Looper.myLooper()!!
        synchronized(lock) { handler = Handler(looper) }
        choreographer = Choreographer.getInstance()
        readyLatch.countDown()
        Looper.loop()
    }

    private fun onAttach(surface: Surface, requestedWidth: Int, requestedHeight: Int) {
        if (released.get() || failed) return
        fallbackWidth = requestedWidth
        fallbackHeight = requestedHeight
        try {
            if (!contextReady) {
                val startNanos = System.nanoTime()
                val core = SceneEglCore()
                try {
                    core.createContext()
                    egl = core
                } catch (t: Throwable) {
                    core.releaseContext()
                    throw t
                }
            }
            val core = egl ?: return
            if (!core.attach(surface)) {
                handleSurfaceAttachFailure(SceneGlException("eglCreateWindowSurface failed"))
                return
            }
            attached = true
            surfaceAttached = true
            lastFrameNanos = 0L
            if (!contextReady) {
                val startNanos = System.nanoTime()
                val prog = SceneGlProgram(assets)
                prog.create()
                program = prog
                contextReady = true
                // 首次建上下文时把相位对齐到确定性桶相位：从第一帧起活动画面与预取定格帧同源同相。
                phaseBaseSeconds = deterministicSceneTime(currentPlan.bodyId, clock()) - elapsedSeconds
                val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "unknown"
                WeatherSceneLog.glInit(tier, renderer, (System.nanoTime() - startNanos) / 1_000_000L)
                mainHandler.post { callbacks.onReady(tier) }
            }
            val width = core.surfaceWidth().takeIf { it > 0 } ?: fallbackWidth
            val height = core.surfaceHeight().takeIf { it > 0 } ?: fallbackHeight
            WeatherSceneLog.surfaceAttach(tier, width, height)
            if (!drawFrame()) {
                handleSurfaceAttachFailure(SceneGlException("first frame draw failed"))
                return
            }
            // 首帧提交后再补 mipmap，不阻塞启动首帧。
            post { runCatching { program?.ensureMipmaps() } }
            surfaceRetryAttempts.set(0)
            mainHandler.post { callbacks.onSurfaceAttached() }
            if (!paused && visible && !released.get()) scheduleNextFrame()
        } catch (t: Throwable) {
            handleFatal(t)
        }
    }

    private fun onDetach() {
        removeFrameCallback()
        if (attached) {
            attached = false
            surfaceAttached = false
            runCatching { egl?.detach() }
            WeatherSceneLog.surfaceDetach(tier)
            mainHandler.post { callbacks.onSurfaceDetached() }
        }
    }

    private fun handleSurfaceAttachFailure(error: Throwable) {
        attached = false
        surfaceAttached = false
        removeFrameCallback()
        runCatching { egl?.detach() }
        WeatherSceneLog.surfaceLost(tier, error.message ?: error.javaClass.simpleName)
        mainHandler.post { callbacks.onSurfaceLost() }
        scheduleSurfaceRetry()
    }

    /** Surface 丢失后按退避有限次重挂最近一次 Surface；重挂成功后恢复活动帧循环。 */
    private fun scheduleSurfaceRetry() {
        if (released.get() || failed) return
        val attempts = surfaceRetryAttempts.incrementAndGet()
        if (attempts > MAX_SURFACE_RETRIES) return
        val surface = lastSurface ?: return
        val width = lastSurfaceWidth
        val height = lastSurfaceHeight
        mainHandler.postDelayed({
            if (released.get() || failed) return@postDelayed
            post { onAttach(surface, width, height) }
        }, SURFACE_RETRY_DELAY_MS * attempts)
    }

    private fun handleFatal(error: Throwable) {
        failed = true
        attached = false
        surfaceAttached = false
        removeFrameCallback()
        cleanupGl()
        WeatherSceneLog.error(tier, "${error.javaClass.simpleName}: ${error.message}")
        mainHandler.post { callbacks.onError(error) }
    }

    private fun scheduleNextFrame() {
        if (released.get() || paused || !visible || !attached) return
        val c = choreographer ?: return
        val cb = frameCallback ?: Choreographer.FrameCallback { frameTimeNanos -> onFrame(frameTimeNanos) }.also { frameCallback = it }
        c.removeFrameCallback(cb)
        c.postFrameCallback(cb)
    }

    private fun removeFrameCallback() {
        val c = choreographer ?: return
        val cb = frameCallback ?: return
        c.removeFrameCallback(cb)
    }

    private fun onFrame(frameTimeNanos: Long) {
        if (released.get() || paused || !visible || !attached) return
        try {
            val dt = if (lastFrameNanos == 0L) {
                0f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, MAX_DT)
            }
            lastFrameNanos = frameTimeNanos
            elapsedSeconds += dt
            if (drawFrame()) {
                if (!released.get() && !paused && visible && attached) scheduleNextFrame()
            } else {
                handleSurfaceLostDuringDraw()
            }
        } catch (t: Throwable) {
            if (released.get()) return
            handleFatal(t)
        }
    }

    private fun handleSurfaceLostDuringDraw() {
        attached = false
        surfaceAttached = false
        removeFrameCallback()
        runCatching { egl?.detach() }
        WeatherSceneLog.surfaceLost(tier, "swapBuffers failed")
        mainHandler.post { callbacks.onSurfaceLost() }
        scheduleSurfaceRetry()
    }

    /** 绘制并提交一帧；返回 false 表示 Surface 已失效。 */
    private fun drawFrame(): Boolean {
        if (released.get() || !attached || failed) return false
        val core = egl ?: return false
        val prog = program ?: return false
        if (!core.hasSurface) return false
        val width = core.surfaceWidth().takeIf { it > 0 } ?: fallbackWidth
        val height = core.surfaceHeight().takeIf { it > 0 } ?: fallbackHeight
        if (width <= 0 || height <= 0) return false
        prog.draw(currentPlan, width, height, elapsedSeconds + phaseBaseSeconds, scrollFraction, heroFraction)
        if (!core.swapBuffers()) {
            val error = EGL14.eglGetError()
            if (released.get() || error == EGL14.EGL_BAD_SURFACE || error == EGL14.EGL_BAD_NATIVE_WINDOW) {
                return false
            }
            throw SceneGlException("eglSwapBuffers failed: $error")
        }
        return true
    }

    private fun drawSnapshot(): Bitmap? {
        if (!attached || failed) return null
        val core = egl ?: return null
        val prog = program ?: return null
        if (!core.hasSurface) return null
        val width = core.surfaceWidth().takeIf { it > 0 } ?: fallbackWidth
        val height = core.surfaceHeight().takeIf { it > 0 } ?: fallbackHeight
        if (width <= 0 || height <= 0) return null
        prog.draw(currentPlan, width, height, elapsedSeconds + phaseBaseSeconds, scrollFraction, heroFraction)
        val bitmap = prog.readPixels(width, height)
        core.swapBuffers()
        if (bitmap != null) WeatherSceneLog.snapshot(tier, width, height)
        return bitmap
    }

    private fun cleanupGl() {
        removeFrameCallback()
        attached = false
        surfaceAttached = false
        runCatching { program?.release() }
        program = null
        runCatching { egl?.detach() }
        runCatching { egl?.releaseContext() }
        egl = null
        contextReady = false
        if (tier.usesGl) WeatherSceneLog.glRelease(tier)
    }

    private companion object {
        const val JOIN_TIMEOUT_MS = 1500L
        const val MAX_DT = 0.05f
        const val MAX_SNAPSHOT_WIDTH = 540
        const val MAX_SNAPSHOT_HEIGHT = 1170
        const val MAX_SURFACE_RETRIES = 4
        const val SURFACE_RETRY_DELAY_MS = 400L
    }
}
