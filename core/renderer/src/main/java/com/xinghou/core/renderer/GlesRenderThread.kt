package com.xinghou.core.renderer

import android.opengl.EGL14
import android.opengl.GLES20
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.Surface
import com.xinghou.core.scene.SceneQuality
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 独立 GL 渲染线程：持有 EGL 上下文与窗口 Surface，用 Choreographer 对齐 vsync 逐帧绘制。
 * 暂停时停止帧回调但保留上下文与纹理；Surface 销毁或 [release] 时按 Grafika 顺序销毁 EGL 资源。
 */
class GlesRenderThread(
    private val surface: Surface,
    initialSpec: SceneRenderSpec,
    initialQuality: SceneQuality,
    initialPaused: Boolean,
    private val phaseProvider: () -> Float,
    private val callbacks: Callbacks,
    private val cloudCutProvider: (() -> Float)? = null,
) : WeatherRenderer {

    interface Callbacks {
        fun onReady(glVersion: String, glRenderer: String)

        fun onError(error: Throwable)
    }

    private val lock = Any()
    private var handler: Handler? = null
    private var thread: Thread? = null
    private val released = AtomicBoolean(false)
    private val errorReported = AtomicBoolean(false)

    @Volatile
    private var paused: Boolean = initialPaused

    @Volatile
    private var spec: SceneRenderSpec = initialSpec

    @Volatile
    private var quality: SceneQuality = initialQuality

    @Volatile
    private var requestedWidth: Int = 0

    @Volatile
    private var requestedHeight: Int = 0

    private var choreographer: Choreographer? = null
    private var frameCallback: Choreographer.FrameCallback? = null
    private var egl: EglCore? = null
    private var program: SkyProgram? = null
    private var particles: ParticleProgram? = null
    private var post: PostProgram? = null
    private var elapsedSeconds = 0f
    private var lastFrameNanos = 0L
    private var skipFrame = false

    fun start() {
        val t = Thread({ runLoop() }, "xinghou-gles-render")
        synchronized(lock) { thread = t }
        t.start()
    }

    override fun setScene(spec: SceneRenderSpec) {
        this.spec = spec
        // 暂停（如关闭动效）时切换天体/天气也要刷新静态帧，避免粒子类型与场景停留在旧画面
        if (paused) {
            post {
                if (paused && !released.get()) {
                    runCatching { drawFrame(0f) }.onFailure { reportError(it) }
                }
            }
        }
    }

    override fun setQuality(quality: SceneQuality) {
        val changed = this.quality != quality
        this.quality = quality
        if (changed) RendererDiagnostics.logQuality(quality)
        if (changed && paused) {
            post {
                if (paused && !released.get()) {
                    runCatching { drawFrame(0f) }.onFailure { reportError(it) }
                }
            }
        }
    }

    override fun setPaused(paused: Boolean) {
        if (this.paused == paused) return
        this.paused = paused
        post {
            RendererDiagnostics.logPaused(paused)
            if (paused) {
                choreographer?.removeFrameCallback(frameCallback)
                lastFrameNanos = 0L
                // 暂停时补绘一帧静态画面，避免降分辨率或离页后表面空白。
                if (!released.get()) runCatching { drawFrame(0f) }.onFailure { reportError(it) }
            } else {
                lastFrameNanos = 0L
                scheduleNextFrame()
            }
        }
    }

    override fun setSize(width: Int, height: Int) {
        requestedWidth = width
        requestedHeight = height
    }

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        val h: Handler?
        val t: Thread?
        synchronized(lock) {
            h = handler
            t = thread
        }
        if (h != null) {
            h.post { Looper.myLooper()?.quitSafely() }
        }
        if (t != null && Thread.currentThread() != t) {
            runCatching { t.join(JOIN_TIMEOUT_MS) }
        }
    }

    private fun post(block: () -> Unit) {
        val h = synchronized(lock) { handler }
        h?.post(block)
    }

    private fun runLoop() {
        val initStartNanos = System.nanoTime()
        Looper.prepare()
        val looper = Looper.myLooper()!!
        val h = Handler(looper)
        synchronized(lock) { handler = h }
        var failure: Throwable? = null
        try {
            if (released.get()) return
            val core = EglCore(preferGles31 = !RendererRuntime.forceGles30)
            egl = core
            core.create(surface)
            val sky = SkyProgram()
            program = sky
            sky.create()
            sky.setSpec(spec)
            sky.setQuality(quality)
            val particleRenderer = ParticleProgram(core.gles31)
            try {
                particleRenderer.create()
                particles = particleRenderer
                RendererDiagnostics.logParticleMode(particleRenderer.mode)
            } catch (t: Throwable) {
                particleRenderer.release()
                particles = null
                RendererDiagnostics.logParticleFallback(t)
            }
            val postRenderer = PostProgram()
            try {
                postRenderer.create()
                post = postRenderer
            } catch (t: Throwable) {
                postRenderer.release()
                post = null
                RendererDiagnostics.logPostFallback(t)
            }
            val glVersion = GLES20.glGetString(GLES20.GL_VERSION) ?: "unknown"
            val glRenderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "unknown"
            runCatching { callbacks.onReady(glVersion, glRenderer) }
            val c = Choreographer.getInstance()
            val cb = Choreographer.FrameCallback { frameTimeNanos -> onFrame(frameTimeNanos) }
            choreographer = c
            frameCallback = cb
            if (released.get()) return
            // 暂停或关闭动效时也先绘制一帧静态画面，避免表面空白（对齐旧 AGSL 静态帧行为）。
            val firstDrawn = drawFrame(0f)
            if (firstDrawn) RendererDiagnostics.logInit((System.nanoTime() - initStartNanos) / 1_000_000L)
            if (firstDrawn && !paused) c.postFrameCallback(cb)
            Looper.loop()
        } catch (t: Throwable) {
            failure = t
        } finally {
            choreographer?.removeFrameCallback(frameCallback)
            frameCallback = null
            choreographer = null
            post?.release()
            post = null
            particles?.release()
            particles = null
            program?.release()
            program = null
            egl?.release()
            egl = null
            synchronized(lock) { handler = null }
            if (failure != null && !released.get()) reportError(failure)
        }
    }

    private fun onFrame(frameTimeNanos: Long) {
        if (released.get() || paused) return
        try {
            val c = choreographer ?: return
            val cb = frameCallback ?: return
            if (!shouldDraw()) {
                c.postFrameCallback(cb)
                return
            }
            val dt = if (lastFrameNanos == 0L) {
                0f
            } else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, MAX_DT)
            }
            lastFrameNanos = frameTimeNanos
            elapsedSeconds += dt
            if (drawFrame(dt) && !released.get() && !paused) c.postFrameCallback(cb)
        } catch (t: Throwable) {
            fail(t)
        }
    }

    /** 绘制并提交一帧；[dt] 为本帧粒子推进步长（暂停静态帧传 0）；返回 false 表示 Surface 已销毁/切换。 */
    private fun drawFrame(dt: Float): Boolean {
        if (released.get()) return false
        val core = egl ?: return false
        val sky = program ?: return false
        val width = core.surfaceWidth().takeIf { it > 0 } ?: requestedWidth.takeIf { it > 0 } ?: 1
        val height = core.surfaceHeight().takeIf { it > 0 } ?: requestedHeight.takeIf { it > 0 } ?: 1
        val currentSpec = spec
        val currentQuality = quality
        sky.setSpec(currentSpec)
        sky.setQuality(currentQuality)
        val postParams = postParamsFor(currentQuality)
        val postRenderer = post
        val postStarted = postRenderer != null && postEnabled(currentQuality) &&
            postRenderer.beginScene(width, height)
        if (postRenderer != null && postEnabled(currentQuality) && !postStarted) {
            RendererDiagnostics.logPostFallback(GlesInitException("post target unavailable"))
        }
        val phase = phaseProvider().let { if (it.isFinite()) it else 0f }
        val moonPhase = com.xinghou.core.scene.MoonPhasePolicy.phaseFor(com.xinghou.core.scene.SceneTime.nowMillis())
        val earthshine = com.xinghou.core.scene.MoonPhasePolicy.earthshine(moonPhase)
        val cloudCut = cloudCutProvider?.invoke()?.takeIf { it.isFinite() }?.coerceIn(0f, 0.95f) ?: 0f
        val phenomena = spec.sky.phenomena
        val precipMode = when {
            phenomena.snowHeaviness > 0.01f -> 2f
            phenomena.rainHeaviness > 0.01f -> 1f
            else -> 0f
        }
        val precipHeavy = when (precipMode) {
            2f -> phenomena.snowHeaviness
            1f -> phenomena.rainHeaviness
            else -> 0f
        }
        val precipQuality = when (quality) {
            SceneQuality.HIGH -> 2f
            SceneQuality.MEDIUM -> 1f
            SceneQuality.LOW -> 0f
            SceneQuality.STATIC -> 0f
        }
        sky.draw(
            width, height, phase, moonPhase, earthshine, cloudCut,
            precipMode = precipMode, precipHeavy = precipHeavy,
            precipQuality = precipQuality, precipFront = 0f,
        )
        particles?.let { renderer ->
            val params = currentSpec.gpu.particle
            renderer.update(dt, elapsedSeconds, params)
            renderer.draw(width, height, elapsedSeconds, params)
        }
        if (postStarted) {
            postRenderer.endSceneAndPresent(width, height, postParams)
            RendererDiagnostics.logPostMode(if (bloomEnabled(currentQuality)) "bloom+aces" else "aces")
        }
        if (!core.swapBuffers()) {
            val error = EGL14.eglGetError()
            // Surface 销毁/切换时的 BAD_SURFACE / BAD_NATIVE_WINDOW 属正常退出路径，交给 onSurface 取消后的 release 收尾，不触发回退。
            if (released.get() || !surface.isValid || error == EGL14.EGL_BAD_SURFACE || error == EGL14.EGL_BAD_NATIVE_WINDOW) {
                return false
            }
            throw GlesInitException("eglSwapBuffers failed: $error")
        }
        return true
    }

    private fun shouldDraw(): Boolean {
        if (quality != SceneQuality.LOW) {
            skipFrame = false
            return true
        }
        // LOW 档每两帧绘制一次（30fps 节流），配合低端设备降档。
        skipFrame = !skipFrame
        return skipFrame
    }

    private fun fail(t: Throwable) {
        if (released.get()) return
        reportError(t)
        choreographer?.removeFrameCallback(frameCallback)
        Looper.myLooper()?.quitSafely()
    }

    private fun reportError(t: Throwable) {
        if (!errorReported.compareAndSet(false, true)) return
        runCatching { callbacks.onError(t) }
    }

    private fun scheduleNextFrame() {
        if (released.get() || paused) return
        val c = choreographer ?: return
        val cb = frameCallback ?: return
        c.removeFrameCallback(cb)
        c.postFrameCallback(cb)
    }

    private companion object {
        const val JOIN_TIMEOUT_MS = 1500L
        const val MAX_DT = 0.05f
    }
}
