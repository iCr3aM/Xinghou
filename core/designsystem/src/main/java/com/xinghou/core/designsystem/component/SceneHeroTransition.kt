package com.xinghou.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.LocalWeatherSceneSnapshots
import com.xinghou.core.weatherscene.cardSnapshotSize
import com.xinghou.core.weatherscene.drawImageCover
import com.xinghou.core.weatherscene.sceneSnapshotSize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

enum class SceneHeroDirection {
    /** 目的地卡片展开到首页 Hero。 */
    EXPAND_TO_HERO,

    /** 首页 Hero 收拢到管理页目的地卡片。 */
    COLLAPSE_TO_CARD,
}

data class SceneHeroTransition(
    val direction: SceneHeroDirection,
    val fromRect: Rect,
    val plan: FramePlan,
    val cornerFromDp: Float,
    val cornerToDp: Float,
    val gestureDriven: Boolean = false,
)

/**
 * 页面级共享容器转场状态：首页 Hero 矩形由首页上报，管理页将选中卡片矩形上报；
 * 转场层只绘制同源场景定格帧（GL 离屏帧），不搬运实时 Surface，避免缩放中闪烁。
 */
class SceneHeroTransitionState {
    /** 首页 Hero 区域的根坐标矩形。 */
    var heroRect by mutableStateOf(Rect.Zero)

    /** 管理页当前选中/待选中卡片的根坐标矩形，用于首页→管理收拢。 */
    var collapseTargetRect by mutableStateOf(Rect.Zero)

    var active by mutableStateOf<SceneHeroTransition?>(null)

    /** 0 = 来源位置，1 = 目标位置；仅在 draw/layer 阶段读取，禁止进入 composition。 */
    var progress by mutableFloatStateOf(1f)

    /**
     * 转场启动时锁定的目标矩形：动画期间首页布局上报的新矩形不再改写锚点，
     * 消除「放大途中目标矩形被改写 → 画面跳变」；`finish()`/`clear()` 复位。
     */
    var lockedTargetRect by mutableStateOf(Rect.Zero)

    /** 首页 Hero 占比，用于渲染与首页一致的场景定格帧。 */
    var heroFraction by mutableFloatStateOf(0.38f)

    /**
     * 从管理页选中城市进入首页时记录目标城市：首页 Pager 直接对齐目标页，
     * 不再恢复旧页后做横向滚动动画。带时间窗避免过期标记误伤后续外部切换。
     */
    private var instantSelectBodyId: String? = null
    private var instantSelectSetAtNanos: Long = 0L
    private var lastStartNanos: Long = 0L
    private var lastStartedBodyId: String? = null

    fun updateHeroFraction(value: Float) {
        heroFraction = value.coerceIn(0.05f, 1f)
    }

    fun playExpand(fromRect: Rect, plan: FramePlan, instantPagerSelect: Boolean = true) {
        if (fromRect.width <= 0f || fromRect.height <= 0f) return
        // 快速连点同一卡片：过渡已在进行时忽略重复启动，避免双动画叠加；不同目标允许打断重启。
        val now = System.nanoTime()
        if (active?.direction == SceneHeroDirection.EXPAND_TO_HERO &&
            lastStartedBodyId == plan.bodyId && now - lastStartNanos < RAPID_TAP_LOCK_NANOS
        ) return
        lastStartNanos = now
        lastStartedBodyId = plan.bodyId
        collapseTargetRect = Rect.Zero
        // 重置陈旧 heroRect：就绪等待必须拿到本次转场期间首页新上报的布局，
        // 旧实现直接复用上次转场遗留矩形起跳，导致起点锚点错误。
        heroRect = Rect.Zero
        instantSelectBodyId = if (instantPagerSelect) plan.bodyId else null
        instantSelectSetAtNanos = System.nanoTime()
        progress = 0f
        active = SceneHeroTransition(
            direction = SceneHeroDirection.EXPAND_TO_HERO,
            fromRect = fromRect,
            plan = plan,
            cornerFromDp = 20f,
            cornerToDp = 0f,
        )
    }

    fun playCollapse(fromRect: Rect, plan: FramePlan) {
        if (fromRect.width <= 0f || fromRect.height <= 0f) return
        lastStartNanos = System.nanoTime()
        lastStartedBodyId = plan.bodyId
        collapseTargetRect = Rect.Zero
        instantSelectBodyId = null
        progress = 0f
        active = SceneHeroTransition(
            direction = SceneHeroDirection.COLLAPSE_TO_CARD,
            fromRect = fromRect,
            plan = plan,
            cornerFromDp = 0f,
            cornerToDp = 20f,
        )
    }

    fun beginBackGesture(fromRect: Rect, plan: FramePlan) {
        if (fromRect.width <= 0f || fromRect.height <= 0f) return
        instantSelectBodyId = null
        // 手势驱动无就绪等待，直接锁定当前首页 Hero 矩形，手势期间布局上报不改锚点。
        lockedTargetRect = if (heroRect.width > 0f && heroRect.height > 0f) heroRect else Rect.Zero
        progress = 0f
        active = SceneHeroTransition(
            direction = SceneHeroDirection.EXPAND_TO_HERO,
            fromRect = fromRect,
            plan = plan,
            cornerFromDp = 20f,
            cornerToDp = 0f,
            gestureDriven = true,
        )
    }

    fun setGestureProgress(value: Float) {
        val current = active ?: return
        if (!current.gestureDriven) return
        progress = value.coerceIn(0f, 1f)
    }

    /** 判断并消费“管理页选择返回需直接对齐 Pager”的标记；只在导航同步逻辑中调用。 */
    fun consumeInstantPagerSelect(bodyId: String): Boolean {
        val valid = instantSelectBodyId == bodyId &&
            System.nanoTime() - instantSelectSetAtNanos <= INSTANT_SELECT_WINDOW_NANOS
        if (valid) instantSelectBodyId = null
        return valid
    }

    fun finish() {
        active = null
        progress = 1f
        collapseTargetRect = Rect.Zero
        lockedTargetRect = Rect.Zero
    }

    fun targetRect(): Rect = when (active?.direction) {
        SceneHeroDirection.EXPAND_TO_HERO -> heroRect
        SceneHeroDirection.COLLAPSE_TO_CARD -> collapseTargetRect
        null -> Rect.Zero
    }

    fun clear() {
        active = null
        progress = 1f
        collapseTargetRect = Rect.Zero
        lockedTargetRect = Rect.Zero
        instantSelectBodyId = null
    }

    private companion object {
        const val INSTANT_SELECT_WINDOW_NANOS = 2_000_000_000L
        const val RAPID_TAP_LOCK_NANOS = 120_000_000L
    }
}

val LocalSceneHeroTransition = staticCompositionLocalOf<SceneHeroTransitionState?> { null }

private fun lerpRect(a: Rect, b: Rect, t: Float): Rect {
    val k = t.coerceIn(0f, 1f)
    return Rect(
        left = a.left + (b.left - a.left) * k,
        top = a.top + (b.top - a.top) * k,
        right = a.right + (b.right - a.right) * k,
        bottom = a.bottom + (b.bottom - a.bottom) * k,
    )
}

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * 转场层：按真实 bounds 在卡片与 Hero 之间绘制同源场景定格帧，圆角连续变化。
 * 所有随进度变化的几何/裁剪都在 Canvas 绘制阶段读取，不触发 composition 重组。
 */
@Composable
fun SceneHeroTransitionOverlay(
    state: SceneHeroTransitionState,
    modifier: Modifier = Modifier,
) {
    val active = state.active
    val motionEnabled = LocalMotionEnabled.current
    val snapshots = LocalWeatherSceneSnapshots.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val (heroWidth, heroHeight) = remember(config.screenWidthDp, config.screenHeightDp, active?.plan?.tier) {
        sceneSnapshotSize(
            config.screenWidthDp,
            config.screenHeightDp,
            active?.plan?.tier ?: com.xinghou.core.weatherscene.QualityTier.HIGH,
        )
    }
    var heroSnapshot by remember(active?.plan?.bodyId) { mutableStateOf<ImageBitmap?>(null) }
    var cardSnapshot by remember(active?.plan?.bodyId) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(active, snapshots, heroWidth, heroHeight, state.heroFraction, state.collapseTargetRect) {
        val current = active ?: return@LaunchedEffect
        val heroFraction = state.heroFraction
        val cardRect = when (current.direction) {
            SceneHeroDirection.EXPAND_TO_HERO -> current.fromRect
            SceneHeroDirection.COLLAPSE_TO_CARD -> state.collapseTargetRect
        }
        // 卡片目标尚未布局时按管理页卡片常规宽高比 (约 3.06) 预取，避免首帧等待。
        val cardAspect = if (cardRect.width > 0f && cardRect.height > 0f) {
            cardRect.width / cardRect.height
        } else {
            3.06f
        }
        val (cardWidth, cardHeight) = cardSnapshotSize(
            (cardAspect * 112f).roundToInt().coerceAtLeast(1),
            112,
            current.plan.tier,
        )
        val cachedHero = snapshots?.peek(current.plan, heroWidth, heroHeight, heroFraction)
        heroSnapshot = cachedHero
        if (cachedHero == null && snapshots != null) {
            snapshots.request(current.plan, heroWidth, heroHeight, heroFraction) { image ->
                if (state.active === current) heroSnapshot = image
            }
        }
        val cachedCard = snapshots?.peek(current.plan, cardWidth, cardHeight, heroFraction, opaque = true)
        cardSnapshot = cachedCard
        if (cachedCard == null && snapshots != null) {
            snapshots.request(current.plan, cardWidth, cardHeight, heroFraction, opaque = true) { image ->
                if (state.active === current) cardSnapshot = image
            }
        }
    }

    LaunchedEffect(active, motionEnabled) {
        val current = active ?: return@LaunchedEffect
        if (current.gestureDriven) return@LaunchedEffect
        if (!motionEnabled) {
            state.finish()
            return@LaunchedEffect
        }
        // 等待目标布局就绪（管理页卡片定位/首帧布局），不在固定 140ms 后草率放弃。
        val ready = withTimeoutOrNull(600) {
            snapshotFlow { state.targetRect().let { it.width > 0f && it.height > 0f } }.first { it }
            true
        } ?: false
        if (!ready || state.active !== current) {
            if (state.active === current) state.finish()
            return@LaunchedEffect
        }
        // 锁定目标矩形：动画期间首页每帧布局上报不再改写锚点，消除放大途中锚点跳变。
        state.lockedTargetRect = state.targetRect()
        state.progress = 0f
        val spec = if (current.direction == SceneHeroDirection.EXPAND_TO_HERO) {
            MotionTokens.Transition.heroExpand
        } else {
            MotionTokens.Transition.heroCollapse
        }
        val anim = Animatable(0f)
        anim.animateTo(1f, spec) {
            if (state.active === current) state.progress = value
        }
        if (state.active === current) state.finish()
    }

    if (active == null) return
    val heroImage = heroSnapshot
    val wideCardImage = cardSnapshot
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                // 覆盖层自身退场 alpha：几何弹簧进入终点段时平滑淡出，
                // finish() 撤除帧 alpha≈0，文字/场景不再被一帧硬显（I2：禁止 active=null 一帧硬撤）。
                val p = state.progress.coerceIn(0f, 1f)
                alpha = 1f - smoothstep(0.82f, 1f, p)
            },
    ) {
        // 仅在绘制阶段读取 progress / 目标矩形，避免每帧重组与重排。
        val p = state.progress.coerceIn(0f, 1f)
        val locked = state.lockedTargetRect
        val target = if (locked.width > 0f && locked.height > 0f) locked else state.targetRect()
        val effectiveTarget = if (target.width > 0f && target.height > 0f) target else active.fromRect
        val rect = lerpRect(active.fromRect, effectiveTarget, p)
        if (rect.width <= 0f || rect.height <= 0f) return@Canvas
        val radiusDp = active.cornerFromDp + (active.cornerToDp - active.cornerFromDp) * p
        val radiusPx = with(density) { radiusDp.dp.toPx() }
        val clip = Path().apply {
            addRoundRect(RoundRect(rect, CornerRadius(radiusPx, radiusPx)))
        }
        clipPath(clip) {
            // 定格帧带 alpha 渐隐时由同源内容色渐变兜底，移除后与首页底层渐变衔接。
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(active.plan.contentTopArgb),
                        Color(active.plan.contentMidArgb),
                        Color(active.plan.contentBottomArgb),
                    ),
                    startY = rect.top,
                    endY = rect.bottom,
                ),
                topLeft = rect.topLeft,
                size = rect.size,
            )
            val dstOffset = androidx.compose.ui.unit.IntOffset(rect.left.roundToInt(), rect.top.roundToInt())
            val dstSize = IntSize(
                rect.width.roundToInt().coerceAtLeast(1),
                rect.height.roundToInt().coerceAtLeast(1),
            )
            // 卡片宽幅帧与整屏 Hero 顶部裁剪帧按进度交叉淡入，始终等比覆盖裁剪，不改变画面宽高比。
            val heroMix = if (active.direction == SceneHeroDirection.EXPAND_TO_HERO) {
                ((p - 0.35f) / 0.50f).coerceIn(0f, 1f)
            } else {
                ((0.65f - p) / 0.50f).coerceIn(0f, 1f)
            }
            if (wideCardImage != null || heroImage != null) {
                // 统一「卡帧在下、Hero 顶裁帧按 heroMix 交叉淡化在上」：定格帧迟到时平滑汇入当前
                // 画面，不再发生单图/fallback 分支硬切换；始终等比覆盖裁剪，不改变画面宽高比。
                if (wideCardImage != null) {
                    drawImageCover(
                        image = wideCardImage,
                        dstOffset = dstOffset,
                        dstSize = dstSize,
                        alpha = if (heroImage != null) 1f - heroMix else 1f,
                    )
                }
                if (heroImage != null) {
                    drawImageCover(
                        image = heroImage,
                        dstOffset = dstOffset,
                        dstSize = dstSize,
                        anchorY = 0f,
                        alpha = if (wideCardImage != null) heroMix else 1f,
                    )
                }
            } else {
                // 定格帧尚未就绪时保持轻量场景感，不出现空白框。
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.10f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.18f),
                        ),
                        startY = rect.top,
                        endY = rect.bottom,
                    ),
                    topLeft = rect.topLeft,
                    size = rect.size,
                )
            }
        }
    }
}
