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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.LocalWeatherSceneSnapshots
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

    /** 首页 Hero 占比，用于渲染与首页一致的场景定格帧。 */
    var heroFraction by mutableFloatStateOf(0.38f)

    /**
     * 从管理页选中城市进入首页时记录目标城市：首页 Pager 直接对齐目标页，
     * 不再恢复旧页后做横向滚动动画。带时间窗避免过期标记误伤后续外部切换。
     */
    private var instantSelectBodyId: String? = null
    private var instantSelectSetAtNanos: Long = 0L

    fun updateHeroFraction(value: Float) {
        heroFraction = value.coerceIn(0.05f, 1f)
    }

    fun playExpand(fromRect: Rect, plan: FramePlan, instantPagerSelect: Boolean = true) {
        if (fromRect.width <= 0f || fromRect.height <= 0f) return
        collapseTargetRect = Rect.Zero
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
        instantSelectBodyId = null
    }

    private companion object {
        const val INSTANT_SELECT_WINDOW_NANOS = 2_000_000_000L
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
    val (snapshotWidth, snapshotHeight) = remember(config.screenWidthDp, config.screenHeightDp, active?.plan?.tier) {
        com.xinghou.core.weatherscene.sceneSnapshotSize(
            config.screenWidthDp,
            config.screenHeightDp,
            active?.plan?.tier ?: com.xinghou.core.weatherscene.QualityTier.HIGH,
        )
    }
    var snapshot by remember(active?.plan?.bodyId) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(active, snapshots, snapshotWidth, snapshotHeight, state.heroFraction) {
        val current = active ?: return@LaunchedEffect
        val heroFraction = state.heroFraction
        val cached = snapshots?.peek(current.plan, snapshotWidth, snapshotHeight, heroFraction)
        snapshot = cached
        if (cached == null && snapshots != null) {
            snapshots.request(current.plan, snapshotWidth, snapshotHeight, heroFraction) { image ->
                if (state.active === current) snapshot = image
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
    val image = snapshot
    Canvas(modifier = modifier.fillMaxSize()) {
        // 仅在绘制阶段读取 progress / 目标矩形，避免每帧重组与重排。
        val p = state.progress.coerceIn(0f, 1f)
        val target = state.targetRect()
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
            if (image != null) {
                drawImage(
                    image = image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                    dstSize = IntSize(
                        rect.width.roundToInt().coerceAtLeast(1),
                        rect.height.roundToInt().coerceAtLeast(1),
                    ),
                    filterQuality = FilterQuality.Medium,
                )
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
