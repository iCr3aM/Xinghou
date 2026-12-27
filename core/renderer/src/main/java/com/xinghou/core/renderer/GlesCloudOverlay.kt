package com.xinghou.core.renderer

import android.opengl.GLES20
import android.opengl.GLES30
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.Surface
import androidx.compose.foundation.AndroidEmbeddedExternalSurface
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.SceneState
import com.xinghou.core.scene.heroPalette
import kotlinx.coroutines.awaitCancellation
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 真 3D 云预深度穿字前景层：
 * 1) 预深度 FBO 用与主场景相同的 3D 云噪声/光照采样，渲染近景云颜色 + 深度；
 * 2) 合成 Pass 以 depthCuttingAlpha(uProgress, uSmooth) 判断云深度是否越过文字层切割面；
 * 3) 独立透明 Surface 置于 Compose 文字之上，GLES 主场景从切割面之后继续积分，避免双重叠加。
 * 失败/STATIC/非地球云条件时由调用方回退现有 AGSL 2D 深度切割。
 */
@Composable
fun GlesCloudOverlay(
    state: SceneState,
    quality: SceneQuality,
    active: Boolean,
    modifier: Modifier = Modifier,
    phaseProvider: (() -> Float)? = null,
    onReady: () -> Unit = {},
    onFailed: () -> Unit = {},
) {
    if (!active) return
    val palette = remember(state.body.condition, state.body.scene, state.body.solarElevationDeg, state.body.solarAzimuthDeg) {
        heroPalette(state.body)
    }
    val spec = remember(state.body, palette, quality, state.theme) {
        SceneRenderSpec.from(state.body, palette, quality, state.theme)
    }
    val controller = remember { CloudOverlayController(spec, quality, false) }
    val latestPhase = rememberUpdatedState(phaseProvider)
    val latestReady = rememberUpdatedState(onReady)
    val latestFailed = rememberUpdatedState(onFailed)
    LaunchedEffect(spec) { controller.setScene(spec) }
    LaunchedEffect(quality) { controller.setQuality(quality) }
    DisposableEffect(Unit) { onDispose { controller.release() } }
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.roundToPx() }
        val heightPx = with(density) { maxHeight.roundToPx() }
        val surfaceSize = remember(widthPx, heightPx, quality) {
            CloudDepthPass.overlaySurfaceSize(widthPx, heightPx, quality)
        }
        if (surfaceSize.width <= 0 || surfaceSize.height <= 0) return@BoxWithConstraints
        AndroidEmbeddedExternalSurface(
            modifier = Modifier.fillMaxSize(),
            isOpaque = false,
            surfaceSize = surfaceSize,
            onInit = {
                onSurface { surface, width, height ->
                    var threadRef: CloudOverlayThread? = null
                    val thread = CloudOverlayThread(
                        surface = surface,
                        initialSpec = controller.spec,
                        initialQuality = controller.quality,
                        initialPaused = false,
                        phaseProvider = { latestPhase.value?.invoke() ?: 0f },
                        callbacks = object : CloudOverlayThread.Callbacks {
                            override fun onReady(glVersion: String, glRenderer: String) {
                                RendererDiagnostics.logCloudOverlay(true)
                                if (controller.isActive(threadRef ?: return)) {
                                    Handler(Looper.getMainLooper()).post { latestReady.value() }
                                }
                            }

                            override fun onError(error: Throwable) {
                                RendererDiagnostics.logCloudOverlay(false, error)
                                if (threadRef?.let { controller.isActive(it) } == true) {
                                    Handler(Looper.getMainLooper()).post { latestFailed.value() }
                                }
                            }
                        },
                    )
                    threadRef = thread
                    controller.attach(thread)
                    thread.setSize(width, height)
                    try {
                        thread.start()
                        awaitCancellation()
                    } finally {
                        controller.detach(thread)
                        thread.release()
                    }
                }
            },
        )
    }
}

private class CloudOverlayController(
    initialSpec: SceneRenderSpec,
    initialQuality: SceneQuality,
    initialPaused: Boolean,
) {
    @Volatile var spec: SceneRenderSpec = initialSpec
        private set
    @Volatile var quality: SceneQuality = initialQuality
        private set
    @Volatile var paused: Boolean = initialPaused
        private set
    private val lock = Any()
    private var current: CloudOverlayThread? = null

    fun setScene(value: SceneRenderSpec) {
        spec = value
        synchronized(lock) { current }?.setScene(value)
    }

    fun setQuality(value: SceneQuality) {
        quality = value
        synchronized(lock) { current }?.setQuality(value)
    }

    fun attach(thread: CloudOverlayThread) {
        synchronized(lock) { current = thread }
    }

    fun detach(thread: CloudOverlayThread) {
        synchronized(lock) { if (current === thread) current = null }
    }

    fun isActive(thread: CloudOverlayThread): Boolean = synchronized(lock) { current === thread }

    fun release() {
        val t = synchronized(lock) { current.also { current = null } }
        t?.release()
    }
}

internal class CloudOverlayThread(
    private val surface: Surface,
    initialSpec: SceneRenderSpec,
    initialQuality: SceneQuality,
    initialPaused: Boolean,
    private val phaseProvider: () -> Float,
    private val callbacks: Callbacks,
) {
    interface Callbacks {
        fun onReady(glVersion: String, glRenderer: String)
        fun onError(error: Throwable)
    }

    private val lock = Any()
    private var handler: Handler? = null
    private var thread: Thread? = null
    private val released = AtomicBoolean(false)
    private val errorReported = AtomicBoolean(false)

    @Volatile private var paused: Boolean = initialPaused
    @Volatile private var spec: SceneRenderSpec = initialSpec
    @Volatile private var quality: SceneQuality = initialQuality
    @Volatile private var requestedWidth = 0
    @Volatile private var requestedHeight = 0

    private var choreographer: Choreographer? = null
    private var frameCallback: Choreographer.FrameCallback? = null
    private var egl: EglCore? = null
    private var program: CloudOverlayProgram? = null
    private var lastFrameNanos = 0L
    private var skipFrame = false

    fun start() {
        val t = Thread({ runLoop() }, "xinghou-gles-cloud-overlay")
        synchronized(lock) { thread = t }
        t.start()
    }

    fun setScene(value: SceneRenderSpec) {
        spec = value
    }

    fun setQuality(value: SceneQuality) {
        quality = value
    }

    fun setSize(width: Int, height: Int) {
        requestedWidth = width
        requestedHeight = height
    }

    fun release() {
        if (!released.compareAndSet(false, true)) return
        val h: Handler?
        val t: Thread?
        synchronized(lock) {
            h = handler
            t = thread
        }
        if (h != null) h.post { Looper.myLooper()?.quitSafely() }
        if (t != null && Thread.currentThread() != t) runCatching { t.join(1500L) }
    }

    private fun runLoop() {
        Looper.prepare()
        val looper = Looper.myLooper() ?: return
        val h = Handler(looper)
        synchronized(lock) { handler = h }
        var failure: Throwable? = null
        try {
            if (released.get()) return
            val core = EglCore(preferGles31 = false)
            egl = core
            core.create(surface)
            val p = CloudOverlayProgram()
            program = p
            p.create()
            val glVersion = GLES20.glGetString(GLES20.GL_VERSION) ?: "unknown"
            val glRenderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "unknown"
            val c = Choreographer.getInstance()
            val cb = Choreographer.FrameCallback { frameTimeNanos -> onFrame(frameTimeNanos) }
            choreographer = c
            frameCallback = cb
            if (released.get()) return
            // 首帧必须成功（含 FBO 创建与深度预通道），之后才通知上层启用切割，避免空层导致云消失。
            if (!drawFrame()) throw GlesInitException("cloud overlay first frame failed")
            runCatching { callbacks.onReady(glVersion, glRenderer) }
            if (!released.get() && !paused) c.postFrameCallback(cb)
            Looper.loop()
        } catch (t: Throwable) {
            failure = t
        } finally {
            choreographer?.removeFrameCallback(frameCallback)
            frameCallback = null
            choreographer = null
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
            // LOW 档与主场景一致每两帧绘制一次（30fps 节流），降低前景云 RAII 步进开销。
            if (quality == SceneQuality.LOW) {
                skipFrame = !skipFrame
                if (skipFrame) {
                    c.postFrameCallback(cb)
                    return
                }
            }
            lastFrameNanos = frameTimeNanos
            if (!drawFrame()) return
            if (!released.get() && !paused) c.postFrameCallback(cb)
        } catch (t: Throwable) {
            fail(t)
        }
    }

    private fun drawFrame(): Boolean {
        if (released.get()) return true
        val core = egl ?: return false
        val p = program ?: return false
        val width = core.surfaceWidth().takeIf { it > 0 } ?: requestedWidth.coerceAtLeast(1)
        val height = core.surfaceHeight().takeIf { it > 0 } ?: requestedHeight.coerceAtLeast(1)
        p.setSpec(spec)
        p.setQuality(quality)
        val phase = phaseProvider().let { if (it.isFinite()) it else 0f }
        if (!p.draw(width, height, phase)) return false
        if (!core.swapBuffers()) {
            val error = android.opengl.EGL14.eglGetError()
            if (released.get()) return true
            throw GlesInitException("overlay eglSwapBuffers failed: $error")
        }
        return true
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
}

/** GLES 预深度 + depthCuttingAlpha 合成程序；持有 3D 云噪声副本与颜色/深度 FBO。 */
internal class CloudOverlayProgram {
    private var vao = 0
    private var prepassProgram = 0
    private var compositeProgram = 0
    private var cloudNoiseTexture = 0
    private var cloudDetailTexture = 0
    private var precipLutTexture = 0
    private var precipAtlasTexture = 0
    private var fbo = 0
    private var colorTex = 0
    private var depthTex = 0
    private var width = 0
    private var height = 0
    private var failed = false

    private var uResolution = -1
    private var uPhase = -1
    private var uSunColor = -1
    private var uHazeColor = -1
    private var uLightDir = -1
    private var uBottom = -1
    private var uMid = -1
    private var uDaylight = -1
    private var uTwilight = -1
    private var uSpin = -1
    private var uCloudNoise = -1
    private var uCloudDetail = -1
    private var uCloudType = -1
    private var uCloudCoverage = -1
    private var uCloudDensity = -1
    private var uCloudAltitude = -1
    private var uCloudThickness = -1
    private var uCloudSteps = -1
    private var uCloudShadowSteps = -1
    private var uCloudWind = -1
    private var uCloudCut = -1
    private var uHorizonY = -1
    private var uColorTexture = -1
    private var uDepthTexture = -1
    private var uProgress = -1
    private var uSmooth = -1
    private var uOverlayExposure = -1
    private var uCompositeResolution = -1
    private var uPrecipMode = -1
    private var uPrecipHeavy = -1
    private var uPrecipQuality = -1
    private var uPrecipFront = -1
    private var uPrecipTime = -1
    private var uPrecipLut = -1
    private var uPrecipAtlas = -1

    private var spec = SceneRenderSpec(
        sky = SkyFramePalette(
            topArgb = 0xFF182238.toInt(), midArgb = 0xFF283A62.toInt(), bottomArgb = 0xFF10172C.toInt(),
            sunArgb = 0xFFF4F7FF.toInt(), hazeArgb = 0xFF3A6289.toInt(),
            sunX = 0.8f, sunY = 0.25f, sunElevationDeg = 35f, daylight = 1f, twilight = 0f, night = 0f,
            starIntensity = 0f, hazeDensity = 0.3f, dust = 0f, mode = SkyFramePalette.MODE_ATMOSPHERE,
        ),
        gpu = SceneGpuParams(
            fog = FogParams(density = 0f, mie = 0.55f, driftSpeed = 0.35f),
            cloud = CloudParams(CloudParams.TYPE_NONE, 0f, 0f, 0f, 0f, 0, 0, 0f),
            particle = ParticleParams(ParticleParams.TYPE_NONE, 0, 0f, 0f, 0f, 0f, 0xFFFFFFFF.toInt()),
            detailLayers = 3,
        ),
    )
    private var quality = SceneQuality.HIGH

    fun setSpec(value: SceneRenderSpec) {
        spec = value
    }

    fun setQuality(value: SceneQuality) {
        quality = value
    }

    fun create() {
        val arrays = IntArray(1)
        GLES30.glGenVertexArrays(1, arrays, 0)
        vao = arrays[0]
        prepassProgram = link(OverlayShaders.VERTEX, OverlayShaders.PREPASS)
        compositeProgram = link(OverlayShaders.VERTEX, OverlayShaders.COMPOSITE)
        val pp = prepassProgram
        uResolution = GLES20.glGetUniformLocation(pp, "uResolution")
        uPhase = GLES20.glGetUniformLocation(pp, "uPhase")
        uSunColor = GLES20.glGetUniformLocation(pp, "uSunColor")
        uHazeColor = GLES20.glGetUniformLocation(pp, "uHazeColor")
        uLightDir = GLES20.glGetUniformLocation(pp, "uLightDir")
        uBottom = GLES20.glGetUniformLocation(pp, "uBottom")
        uMid = GLES20.glGetUniformLocation(pp, "uMid")
        uDaylight = GLES20.glGetUniformLocation(pp, "uDaylight")
        uTwilight = GLES20.glGetUniformLocation(pp, "uTwilight")
        uSpin = GLES20.glGetUniformLocation(pp, "uSpin")
        uCloudNoise = GLES20.glGetUniformLocation(pp, "uCloudNoise")
        uCloudDetail = GLES20.glGetUniformLocation(pp, "uCloudDetail")
        uCloudType = GLES20.glGetUniformLocation(pp, "uCloudType")
        uCloudCoverage = GLES20.glGetUniformLocation(pp, "uCloudCoverage")
        uCloudDensity = GLES20.glGetUniformLocation(pp, "uCloudDensity")
        uCloudAltitude = GLES20.glGetUniformLocation(pp, "uCloudAltitude")
        uCloudThickness = GLES20.glGetUniformLocation(pp, "uCloudThickness")
        uCloudSteps = GLES20.glGetUniformLocation(pp, "uCloudSteps")
        uCloudShadowSteps = GLES20.glGetUniformLocation(pp, "uCloudShadowSteps")
        uCloudWind = GLES20.glGetUniformLocation(pp, "uCloudWind")
        uCloudCut = GLES20.glGetUniformLocation(pp, "uCloudCut")
        uHorizonY = GLES20.glGetUniformLocation(pp, "uHorizonY")
        val cp = compositeProgram
        uColorTexture = GLES20.glGetUniformLocation(cp, "uColorTexture")
        uDepthTexture = GLES20.glGetUniformLocation(cp, "uDepthTexture")
        uProgress = GLES20.glGetUniformLocation(cp, "uProgress")
        uSmooth = GLES20.glGetUniformLocation(cp, "uSmooth")
        uOverlayExposure = GLES20.glGetUniformLocation(cp, "uExposure")
        uCompositeResolution = GLES20.glGetUniformLocation(cp, "uOverlayResolution")
        uPrecipMode = GLES20.glGetUniformLocation(cp, "uPrecipMode")
        uPrecipHeavy = GLES20.glGetUniformLocation(cp, "uPrecipHeavy")
        uPrecipQuality = GLES20.glGetUniformLocation(cp, "uPrecipQuality")
        uPrecipFront = GLES20.glGetUniformLocation(cp, "uPrecipFront")
        uPrecipTime = GLES20.glGetUniformLocation(cp, "uPrecipTime")
        uPrecipLut = GLES20.glGetUniformLocation(cp, "uPrecipLut")
        uPrecipAtlas = GLES20.glGetUniformLocation(cp, "uPrecipAtlas")
        cloudNoiseTexture = createCloudNoiseTexture(CloudNoise.shapeData(), CloudNoise.SHAPE_SIZE, GLES30.GL_RED, GLES30.GL_R8)
        cloudDetailTexture = createCloudNoiseTexture(CloudNoise.detailData(), CloudNoise.DETAIL_SIZE, GLES30.GL_RG, GLES30.GL_RG8)
        precipLutTexture = createMatrixTexture(PrecipTexture.lutBytes(), PrecipTexture.SIZE, repeat = true)
        precipAtlasTexture = createMatrixTexture(PrecipTexture.atlasBytes(), PrecipTexture.SIZE, repeat = false)
    }

    private fun createMatrixTexture(bytes: ByteArray, size: Int, repeat: Boolean): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val tex = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.position(0)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, size, size, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        return tex
    }

    private fun createCloudNoiseTexture(bytes: ByteArray, size: Int, format: Int, internalFormat: Int): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val tex = textures[0]
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, tex)
        GLES20.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES20.GL_REPEAT)
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.position(0)
        GLES30.glTexImage3D(GLES30.GL_TEXTURE_3D, 0, internalFormat, size, size, size, 0, format, GLES20.GL_UNSIGNED_BYTE, buffer)
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        return tex
    }

    fun draw(width: Int, height: Int, phase: Float): Boolean {
        if (prepassProgram == 0 || compositeProgram == 0 || failed) return false
        if (!ensureTargets(width, height)) return false
        val cloud = spec.gpu.cloud
        val sky = spec.sky
        val steps = CloudDepthPass.overlaySteps(quality)
        if (steps <= 0 || cloud.steps <= 0) return false
        val progress = CloudDepthPass.cutProgress(phase)
        val smooth = CloudDepthPass.FOREGROUND_WINDOW
        val cutEnd = (progress + smooth).coerceIn(0.02f, 0.96f)

        // Pass 1: 预深度 FBO 写入前景云颜色（premultiplied）与深度。
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_ALWAYS)
        GLES20.glDepthMask(true)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClearDepthf(1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(prepassProgram)
        if (uResolution >= 0) GLES20.glUniform2f(uResolution, width.toFloat(), height.toFloat())
        if (uPhase >= 0) GLES20.glUniform1f(uPhase, phase)
        if (uSunColor >= 0) setColor(uSunColor, sky.sunArgb)
        if (uHazeColor >= 0) setColor(uHazeColor, sky.hazeArgb)
        if (uLightDir >= 0) GLES20.glUniform3f(uLightDir, sky.lightX, sky.lightY, sky.lightZ)
        if (uBottom >= 0) setColor(uBottom, sky.bottomArgb)
        if (uMid >= 0) setColor(uMid, sky.midArgb)
        if (uDaylight >= 0) GLES20.glUniform1f(uDaylight, sky.daylight)
        if (uTwilight >= 0) GLES20.glUniform1f(uTwilight, sky.twilight)
        if (uSpin >= 0) GLES20.glUniform1f(uSpin, sky.spin)
        if (uCloudType >= 0) GLES20.glUniform1f(uCloudType, cloud.type.toFloat())
        if (uCloudCoverage >= 0) GLES20.glUniform1f(uCloudCoverage, cloud.coverage)
        if (uCloudDensity >= 0) GLES20.glUniform1f(uCloudDensity, cloud.density)
        if (uCloudAltitude >= 0) GLES20.glUniform1f(uCloudAltitude, cloud.altitude)
        if (uCloudThickness >= 0) GLES20.glUniform1f(uCloudThickness, cloud.thickness)
        if (uCloudSteps >= 0) GLES20.glUniform1f(uCloudSteps, steps.toFloat())
        if (uCloudShadowSteps >= 0) GLES20.glUniform1f(uCloudShadowSteps, 0f)
        if (uCloudWind >= 0) GLES20.glUniform1f(uCloudWind, cloud.wind)
        if (uCloudCut >= 0) GLES20.glUniform1f(uCloudCut, cutEnd)
        if (uHorizonY >= 0) GLES20.glUniform1f(uHorizonY, 0.62f)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, cloudNoiseTexture)
        if (uCloudNoise >= 0) GLES20.glUniform1i(uCloudNoise, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, cloudDetailTexture)
        if (uCloudDetail >= 0) GLES20.glUniform1i(uCloudDetail, 2)
        GLES30.glBindVertexArray(vao)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)

        // Pass 2: 读取预深度 FBO，depthCuttingAlpha 决定前景云是否越过文字层。
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(compositeProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTex)
        if (uColorTexture >= 0) GLES20.glUniform1i(uColorTexture, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, depthTex)
        if (uDepthTexture >= 0) GLES20.glUniform1i(uDepthTexture, 1)
        if (uProgress >= 0) GLES20.glUniform1f(uProgress, progress)
        if (uSmooth >= 0) GLES20.glUniform1f(uSmooth, smooth)
        if (uOverlayExposure >= 0) GLES20.glUniform1f(uOverlayExposure, sky.exposure)
        if (uCompositeResolution >= 0) GLES20.glUniform2f(uCompositeResolution, width.toFloat(), height.toFloat())
        val ph = spec.sky.phenomena
        val pMode = when {
            ph.snowHeaviness > 0.01f -> 2f
            ph.rainHeaviness > 0.01f -> 1f
            else -> 0f
        }
        val pHeavy = when (pMode) {
            2f -> ph.snowHeaviness
            1f -> ph.rainHeaviness
            else -> 0f
        }
        val pQuality = when (quality) {
            SceneQuality.HIGH -> 2f
            SceneQuality.MEDIUM -> 1f
            SceneQuality.LOW -> 0f
            SceneQuality.STATIC -> 0f
        }
        if (uPrecipMode >= 0) GLES20.glUniform1f(uPrecipMode, pMode)
        if (uPrecipHeavy >= 0) GLES20.glUniform1f(uPrecipHeavy, pHeavy)
        if (uPrecipQuality >= 0) GLES20.glUniform1f(uPrecipQuality, pQuality)
        if (uPrecipFront >= 0) GLES20.glUniform1f(uPrecipFront, 1f)
        if (uPrecipTime >= 0) GLES20.glUniform1f(uPrecipTime, phase)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, precipLutTexture)
        if (uPrecipLut >= 0) GLES20.glUniform1i(uPrecipLut, 3)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, precipAtlasTexture)
        if (uPrecipAtlas >= 0) GLES20.glUniform1i(uPrecipAtlas, 4)
        GLES30.glBindVertexArray(vao)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glUseProgram(0)
        return true
    }

    private fun ensureTargets(w: Int, h: Int): Boolean {
        if (w <= 0 || h <= 0 || failed) return false
        if (w == width && h == height && fbo != 0) return true
        releaseTargets()
        try {
            width = w
            height = h
            colorTex = createColorTexture(w, h)
            depthTex = createDepthTexture(w, h)
            val fbs = IntArray(1)
            GLES20.glGenFramebuffers(1, fbs, 0)
            fbo = fbs[0]
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, colorTex, 0)
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES20.GL_TEXTURE_2D, depthTex, 0)
            val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) throw GlesInitException("cloud overlay fbo incomplete: $status")
            return true
        } catch (t: Throwable) {
            releaseTargets()
            width = 0
            height = 0
            failed = true
            return false
        }
    }

    private fun createColorTexture(w: Int, h: Int): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val tex = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        return tex
    }

    private fun createDepthTexture(w: Int, h: Int): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val tex = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT16, w, h, 0, GLES30.GL_DEPTH_COMPONENT, GLES20.GL_UNSIGNED_SHORT, null)
        return tex
    }

    private fun releaseTargets() {
        if (fbo != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
            fbo = 0
        }
        if (colorTex != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(colorTex), 0)
            colorTex = 0
        }
        if (depthTex != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(depthTex), 0)
            depthTex = 0
        }
    }

    private fun link(vertexSource: String, fragmentSource: String): Int {
        val vs = compile(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        if (program == 0) throw GlesInitException("cloud overlay program creation failed")
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw GlesInitException("cloud overlay link failed: $log")
        }
        return program
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) throw GlesInitException("cloud overlay shader create failed")
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw GlesInitException("cloud overlay shader compile failed: $log")
        }
        return shader
    }

    private fun setColor(location: Int, argb: Int) {
        GLES20.glUniform3f(
            location,
            ((argb shr 16) and 0xFF) / 255f,
            ((argb shr 8) and 0xFF) / 255f,
            (argb and 0xFF) / 255f,
        )
    }

    fun release() {
        releaseTargets()
        if (precipAtlasTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(precipAtlasTexture), 0)
            precipAtlasTexture = 0
        }
        if (precipLutTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(precipLutTexture), 0)
            precipLutTexture = 0
        }
        if (cloudNoiseTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(cloudNoiseTexture), 0)
            cloudNoiseTexture = 0
        }
        if (cloudDetailTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(cloudDetailTexture), 0)
            cloudDetailTexture = 0
        }
        if (vao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
            vao = 0
        }
        if (prepassProgram != 0) {
            GLES20.glDeleteProgram(prepassProgram)
            prepassProgram = 0
        }
        if (compositeProgram != 0) {
            GLES20.glDeleteProgram(compositeProgram)
            compositeProgram = 0
        }
    }
}

internal object OverlayShaders {
    const val VERTEX: String = """#version 300 es
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

    val PREPASS: String = """#version 300 es
precision highp float;
in vec2 vUv;
uniform vec2 uResolution;
uniform float uPhase;
uniform vec3 uSunColor;
uniform vec3 uHazeColor;
uniform vec3 uLightDir;
uniform vec3 uBottom;
uniform vec3 uMid;
uniform float uDaylight;
uniform float uTwilight;
uniform float uSpin;
uniform highp sampler3D uCloudNoise;
uniform highp sampler3D uCloudDetail;
uniform float uCloudType;
uniform float uCloudCoverage;
uniform float uCloudDensity;
uniform float uCloudAltitude;
uniform float uCloudThickness;
uniform float uCloudSteps;
uniform float uCloudShadowSteps;
uniform float uCloudWind;
uniform float uCloudCut;
uniform float uHorizonY;
out vec4 fragColor;
${CloudShader.GLSL}
void main() {
    float aspect = uResolution.x / max(uResolution.y, 1.0);
    // 云场景约定 uv 自底向上；前景层写入归一化云深度作为预深度。
    float depth;
    vec4 c = cloudForeground(vUv, aspect, depth);
    fragColor = c;
    gl_FragDepth = clamp(depth, 0.0, 1.0);
}
"""

    const val COMPOSITE: String = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uColorTexture;
uniform highp sampler2D uDepthTexture;
uniform float uProgress;
uniform float uSmooth;
uniform float uExposure;
uniform vec2 uOverlayResolution;
out vec4 fragColor;
${PrecipShader.GLSL}

vec3 aces(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

float depthCuttingAlpha(float depth, float progress, float smoothW) {
    float lo = clamp(progress - smoothW, 0.0, 1.0);
    float hi = clamp(progress + smoothW, lo + 0.0001, 1.0);
    float t = clamp((depth - lo) / (hi - lo), 0.0, 1.0);
    return 1.0 - t * t * (3.0 - 2.0 * t);
}

void main() {
    vec4 c = texture(uColorTexture, vUv);
    float d = texture(uDepthTexture, vUv).r;
    float cut = depthCuttingAlpha(d, uProgress, uSmooth);
    // 与主场景 PostProgram 同式 ACES 色调映射，避免前景云线性值过曝成白块。
    vec3 lin = c.rgb * uExposure / max(c.a, 0.001);
    vec3 mapped = aces(lin) * c.a;
    vec3 baseRgb = mapped * cut;
    float baseA = c.a * cut;
    // 近景降水层（文字上方）：按 uPrecipFront=1 只画近层，与远层/云按预乘 alpha 正确合成。
    vec4 nearP = applyPrecipField(vUv, uOverlayResolution.x / max(uOverlayResolution.y, 1.0));
    vec3 pRgb = clamp(nearP.rgb * 1.12, 0.0, 1.0);
    float pA = clamp(nearP.a, 0.0, 0.92);
    fragColor = vec4(pRgb + (1.0 - pA) * baseRgb, pA + (1.0 - pA) * baseA);
}
"""
}
