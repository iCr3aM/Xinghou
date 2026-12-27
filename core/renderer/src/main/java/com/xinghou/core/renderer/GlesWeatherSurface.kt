package com.xinghou.core.renderer

import android.os.Handler
import android.os.Looper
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.SceneState
import com.xinghou.core.scene.heroPalette
import com.xinghou.core.scene.tier
import kotlinx.coroutines.awaitCancellation

/**
 * GL 表面尺寸：动画档位共用稳定的全尺寸表面，避免质量档切换触发 Surface 重建/黑帧；
 * 质量档只影响内部帧预算，STATIC 不走 GL 返回 Zero。
 */
fun glesSurfaceSize(widthPx: Int, heightPx: Int, quality: SceneQuality): IntSize {
    if (widthPx <= 0 || heightPx <= 0) return IntSize.Zero
    if (quality == SceneQuality.STATIC) return IntSize.Zero
    return IntSize(widthPx, heightPx)
}

private class GlesSurfaceController(
    initialSpec: SceneRenderSpec,
    initialQuality: SceneQuality,
    initialPaused: Boolean,
) {
    @Volatile
    var spec: SceneRenderSpec = initialSpec
        private set

    @Volatile
    var quality: SceneQuality = initialQuality
        private set

    @Volatile
    var paused: Boolean = initialPaused
        private set

    private val lock = Any()
    private var current: GlesRenderThread? = null

    fun setScene(value: SceneRenderSpec) {
        spec = value
        synchronized(lock) { current }?.setScene(value)
    }

    fun setQuality(value: SceneQuality) {
        quality = value
        synchronized(lock) { current }?.setQuality(value)
    }

    fun setPaused(value: Boolean) {
        paused = value
        synchronized(lock) { current }?.setPaused(value)
    }

    fun attach(thread: GlesRenderThread) {
        synchronized(lock) { current = thread }
    }

    fun detach(thread: GlesRenderThread) {
        synchronized(lock) { if (current === thread) current = null }
    }

    fun isActive(thread: GlesRenderThread): Boolean = synchronized(lock) { current === thread }

    fun release() {
        val t = synchronized(lock) { current.also { current = null } }
        t?.release()
    }
}

/**
 * 轻量 GLES 天气场景表面：内部使用 `AndroidEmbeddedExternalSurface` 承载独立渲染线程，
 * 能力不足、STATIC 档或 GL 初始化/绘制失败时自动走 [fallback]（现有 AGSL/写实回退路径）。
 */
@Composable
fun GlesWeatherSurface(
    state: SceneState,
    quality: SceneQuality,
    paused: Boolean,
    modifier: Modifier = Modifier,
    phaseProvider: (() -> Float)? = null,
    cloudCutProvider: (() -> Float)? = null,
    onFallback: () -> Unit = {},
    fallback: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val backend = remember(context) { RendererRuntime.backendFor(context) }
    remember(backend) { RendererDiagnostics.logBackend(backend) }
    var failed by remember { mutableStateOf(false) }
    if (!backend.isGles || failed || quality == SceneQuality.STATIC) {
        fallback()
        return
    }
    val palette = remember(state.body.condition, state.body.scene, state.body.solarElevationDeg, state.body.solarAzimuthDeg) {
        heroPalette(state.body)
    }
    val spec = remember(state.body, palette, quality, state.theme) {
        SceneRenderSpec.from(state.body, palette, quality, state.theme)
    }
    val controller = remember { GlesSurfaceController(spec, quality, paused) }
    val latestPhase = rememberUpdatedState(phaseProvider)
    val latestCloudCut = rememberUpdatedState(cloudCutProvider)
    LaunchedEffect(paused) { controller.setPaused(paused) }
    LaunchedEffect(quality) { controller.setQuality(quality) }
    LaunchedEffect(spec) { controller.setScene(spec) }
    DisposableEffect(Unit) {
        onDispose { controller.release() }
    }
    val latestOnFallback = rememberUpdatedState(onFallback)
    val failOnce: (GlesRenderThread, Throwable) -> Unit = remember(controller, backend) {
        { thread, error ->
            if (controller.isActive(thread)) {
                RendererDiagnostics.logFallback(backend, error)
                Handler(Looper.getMainLooper()).post {
                    failed = true
                    latestOnFallback.value()
                }
            }
        }
    }
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.roundToPx() }
        val heightPx = with(density) { maxHeight.roundToPx() }
        val surfaceSize = remember(widthPx, heightPx, quality) { glesSurfaceSize(widthPx, heightPx, quality) }
        AndroidEmbeddedExternalSurface(
            modifier = Modifier.fillMaxSize(),
            isOpaque = false,
            surfaceSize = surfaceSize,
            onInit = {
                onSurface { surface, width, height ->
                    var threadRef: GlesRenderThread? = null
                    val thread = GlesRenderThread(
                        surface = surface,
                        initialSpec = controller.spec,
                        initialQuality = controller.quality,
                        initialPaused = controller.paused,
                        phaseProvider = { latestPhase.value?.invoke() ?: 0f },
                        cloudCutProvider = { latestCloudCut.value?.invoke() ?: 0f },
                        callbacks = object : GlesRenderThread.Callbacks {
                            override fun onReady(glVersion: String, glRenderer: String) {
                                RendererDiagnostics.logGlReady(glVersion, glRenderer)
                            }

                            override fun onError(error: Throwable) {
                                threadRef?.let { failOnce(it, error) }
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
