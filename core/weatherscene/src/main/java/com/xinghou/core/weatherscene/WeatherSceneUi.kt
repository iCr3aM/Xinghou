package com.xinghou.core.weatherscene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.AndroidEmbeddedExternalSurface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.xinghou.core.weatherscene.gl.SceneSession
import com.xinghou.core.weatherscene.gl.SceneSessionCallbacks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

/** 会话状态：Compose 只观察这些状态位，不参与 GL 线程调度。 */
class WeatherSceneStatus {
    var ready by mutableStateOf(false)
    var surfaceReady by mutableStateOf(false)
    var staticReady by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var surfaceLost by mutableStateOf(false)
}

private object WeatherOverlayCache {
    // 管理页/首页优先使用 GL 定格帧，静态叠加图仅作无 GL/首帧回退；6 张上限约 12MB。
    private val lru = object : LruCache<String, ImageBitmap>(6) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = 1
    }

    fun peek(name: String): ImageBitmap? = synchronized(lru) { lru.get(name) }

    suspend fun load(context: Context, name: String): ImageBitmap? {
        peek(name)?.let { return it }
        val appContext = context.applicationContext
        val image = withContext(Dispatchers.IO) {
            runCatching {
                appContext.assets.open("weatherscene/overlay_$name.png").use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()
        } ?: return null
        val bitmap = image.asImageBitmap()
        synchronized(lru) { lru.put(name, bitmap) }
        return bitmap
    }
}

/**
 * 纯 Compose 静态回退/缩略图：色板渐变 + 预烘焙整景叠加图 + 底部淡出。
 * 仅用于无 GL 兜底、管理页缩略图、切页拖动时的同源预览；不运行任何实时渲染。
 */
@Composable
fun StaticSceneBackdrop(
    plan: FramePlan,
    modifier: Modifier = Modifier,
    overlayAlpha: Float = 1f,
    fadeOutProvider: (() -> Pair<Float, Float>)? = null,
    anchorY: Float = 0.5f,
    onReady: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val overlayName = plan.staticOverlayName()
    // produceState 的键只重启加载，不会丢弃上一张图；切页必须同时隔离位图状态。
    val image = if (overlayName == null) null else key(overlayName) {
        produceState<ImageBitmap?>(initialValue = WeatherOverlayCache.peek(overlayName)) {
            value = WeatherOverlayCache.load(context, overlayName)
        }.value
    }
    // 静态档也等叠加纹理，不能把纯底色误报成已加载。资源缺失由开屏超时放行。
    if (onReady != null && (overlayName == null || image != null)) {
        LaunchedEffect(overlayName) {
            androidx.compose.runtime.withFrameNanos { }
            onReady()
        }
    }
    val topColor = Color(plan.topArgb)
    val midColor = Color(plan.midArgb)
    // 首页回退态（fadeOutProvider != null）底部与 live GL 全出血交接对齐：
    // GL 在 hero 以下绘制 contentBottom scrim，静态回退底部改用同一色，交接无底部色带跳变。
    val bottomColor = if (fadeOutProvider != null) Color(plan.contentBottomArgb) else Color(plan.bottomArgb)
    val layered = if (fadeOutProvider != null) {
        modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    } else {
        modifier
    }
    Canvas(modifier = layered) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(0f to topColor, 0.52f to midColor, 1f to bottomColor),
                startY = 0f,
                endY = h,
            ),
            size = size,
        )
        val frame = image
        if (overlayName == null) {
            drawLocalAtmosphere(plan, overlayAlpha.coerceIn(0f, 1f))
        } else if (frame != null) {
            drawImageCover(
                image = frame,
                dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
                anchorY = anchorY,
                alpha = overlayAlpha.coerceIn(0f, 1f),
                filterQuality = FilterQuality.High,
            )
        } else {
            // 位图尚未解码时先铺一层柔光保证不出现空白
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.35f to Color.White.copy(alpha = 0.10f),
                    0.55f to Color.Transparent,
                ),
                size = size,
            )
        }
        if (fadeOutProvider != null) {
            val range = fadeOutProvider()
            val start = range.first.coerceIn(0f, 1f)
            val end = range.second.coerceIn(start, 1f)
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.Black,
                        start to Color.Black,
                        end to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                    startY = 0f,
                    endY = h,
                ),
                size = size,
                blendMode = BlendMode.DstIn,
            )
        }
    }
}

/** 跨路由持有的会话容器：导航到管理/添加页时保持 EGL 上下文与纹理，返回首页只重挂 Surface。 */
class WeatherSceneSessionHolder {
    val status = WeatherSceneStatus()
    var session: SceneSession? = null
        private set
    private var created: Boolean = false

    fun ensure(context: Context, tier: QualityTier, initialPlan: FramePlan): SceneSession? {
        if (created) return session
        created = true
        session = if (!tier.usesGl) {
            null
        } else {
            SceneSession(
                tier = tier,
                assets = context.applicationContext.assets,
                initialPlan = initialPlan,
                callbacks = object : SceneSessionCallbacks {
                    override fun onReady(tier: QualityTier) {
                        status.ready = true
                        status.failed = false
                    }

                    override fun onSurfaceAttached() {
                        status.surfaceReady = true
                        status.surfaceLost = false
                    }

                    override fun onSurfaceDetached() {
                        status.surfaceReady = false
                        status.surfaceLost = false
                    }

                    override fun onSurfaceLost() {
                        status.surfaceReady = false
                        status.surfaceLost = true
                    }

                    override fun onError(error: Throwable) {
                        status.failed = true
                        status.surfaceReady = false
                    }
                },
            )
        }
        return session
    }

    fun release() {
        session?.release()
        session = null
        created = false
        status.ready = false
        status.staticReady = false
        status.failed = false
        status.surfaceReady = false
        status.surfaceLost = false
    }
}

/** 由首页/应用持有：启动时定档，整个会话生命周期内只创建一个 GL 会话。 */
@Composable
fun rememberWeatherSceneSession(
    initialPlan: FramePlan,
    tier: QualityTier,
    holder: WeatherSceneSessionHolder? = null,
): Pair<SceneSession?, WeatherSceneStatus> {
    val context = LocalContext.current
    val actualHolder = holder ?: remember { WeatherSceneSessionHolder() }
    val session = remember(actualHolder, tier) { actualHolder.ensure(context, tier, initialPlan) }
    if (holder == null) {
        androidx.compose.runtime.DisposableEffect(actualHolder) {
            onDispose { actualHolder.release() }
        }
    }
    return session to actualHolder.status
}

/**
 * 页面级固定场景宿主：独立于列表条目，不参与列表销毁；滚动只更新视差与淡出范围。
 * 有 GL 会话时走单 Surface，首帧未就绪/Surface 丢失/GL 不可用时用同源静态回退覆盖。
 */
@Composable
fun WeatherSceneHost(
    session: SceneSession?,
    status: WeatherSceneStatus,
    frame: () -> SceneFrame,
    handoffAlpha: State<Float>,
    modifier: Modifier = Modifier,
) {
    val tier = session?.tier ?: QualityTier.STATIC
    val useGl = session != null && tier.usesGl && !status.failed
    val showFallback by remember(useGl) {
        derivedStateOf { !useGl || !status.surfaceReady }
    }
    val latestFrame by rememberUpdatedState(frame)
    // 同一个 snapshot 读取页对、手势和两侧纵向位置，避免停稳页回写抢在位置帧之前。
    LaunchedEffect(session) {
        if (session != null) snapshotFlow { latestFrame() }.collect { session.setFrame(it) }
    }
    Box(modifier = modifier) {
        if (useGl) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val density = LocalDensity.current
                val widthPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
                val heightPx = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
                val surfaceSize = remember(widthPx, heightPx, tier) {
                    IntSize(
                        (widthPx * tier.internalScale).toInt().coerceAtLeast(1),
                        (heightPx * tier.internalScale).toInt().coerceAtLeast(1),
                    )
                }
                AndroidEmbeddedExternalSurface(
                    modifier = Modifier.fillMaxSize(),
                    isOpaque = false,
                    surfaceSize = surfaceSize,
                    onInit = {
                        onSurface { surface, width, height ->
                            session.setFrame(latestFrame())
                            session.attachSurface(surface, width, height)
                            try {
                                awaitCancellation()
                            } finally {
                                session.detachSurface()
                            }
                        }
                    },
                )
            }
        }
        // 首帧及重挂后渐退兜底。淡出完成直接卸载，不给常态帧增加离屏合成。
        val fading by remember(handoffAlpha) { derivedStateOf { handoffAlpha.value > 0f } }
        if (showFallback || fading) {
            // 无 GL 或 Surface 恢复期间也沿相同页距交叉淡变，不等 settledPage 才替换整屏。
            val plans by remember {
                derivedStateOf { latestFrame().let { it.left.plan to it.right?.plan } }
            }
            StaticSceneBackdrop(
                plan = plans.first,
                onReady = if (!useGl && !status.staticReady) ({ status.staticReady = true }) else null,
                fadeOutProvider = {
                    val current = latestFrame()
                    TransitionMask.fadeRange(current.heroFraction, current.left.scrollFraction)
                },
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (showFallback) 1f else handoffAlpha.value },
            )
            plans.second?.let { right ->
                StaticSceneBackdrop(
                    plan = right,
                    fadeOutProvider = {
                        val current = latestFrame()
                        TransitionMask.fadeRange(current.heroFraction, current.right?.scrollFraction ?: 0f)
                    },
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        alpha = latestFrame().rightWeight * (if (showFallback) 1f else handoffAlpha.value)
                    },
                )
            }
        }
    }
}
