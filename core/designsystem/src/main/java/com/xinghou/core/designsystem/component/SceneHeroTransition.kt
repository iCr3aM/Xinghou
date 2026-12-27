package com.xinghou.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.StaticSceneBackdrop
import kotlinx.coroutines.delay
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
 * 转场层只绘制同源静态定格画面，不搬运实时 Surface，避免缩放中闪烁。
 */
class SceneHeroTransitionState {
    /** 首页 Hero 区域的根坐标矩形。 */
    var heroRect by mutableStateOf(Rect.Zero)

    /** 管理页当前选中/待选中卡片的根坐标矩形，用于首页→管理收拢。 */
    var collapseTargetRect by mutableStateOf(Rect.Zero)

    var active by mutableStateOf<SceneHeroTransition?>(null)

    /** 0 = 来源位置，1 = 目标位置。 */
    var progress by mutableFloatStateOf(1f)

    fun playExpand(fromRect: Rect, plan: FramePlan) {
        if (fromRect.width <= 0f || fromRect.height <= 0f) return
        collapseTargetRect = Rect.Zero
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
 * 转场层：按真实 bounds 在卡片与 Hero 之间插值绘制同源静态画面，圆角连续变化；
 * 卡片离屏/布局未就绪/关闭动效时自动退化清除，不做半截动画。
 */
@Composable
fun SceneHeroTransitionOverlay(
    state: SceneHeroTransitionState,
    modifier: Modifier = Modifier,
) {
    val active = state.active
    val motionEnabled = LocalMotionEnabled.current
    val density = LocalDensity.current
    val target = state.targetRect()
    val targetReady = target.width > 0f && target.height > 0f

    LaunchedEffect(active, targetReady) {
        val current = active ?: return@LaunchedEffect
        if (current.gestureDriven) return@LaunchedEffect
        if (!targetReady) {
            delay(140)
            if (state.active === current) state.finish()
            return@LaunchedEffect
        }
        if (!motionEnabled) {
            state.finish()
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
    val effectiveTarget = if (targetReady) target else active.fromRect
    val p = if (targetReady) state.progress else 0f
    val rect = lerpRect(active.fromRect, effectiveTarget, p)
    if (rect.width <= 0f || rect.height <= 0f) return
    val radius = active.cornerFromDp + (active.cornerToDp - active.cornerFromDp) * p.coerceIn(0f, 1f)
    val width = with(density) { rect.width.toDp() }
    val height = with(density) { rect.height.toDp() }
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(width, height)
                .clip(RoundedCornerShape(radius.coerceAtLeast(0f).dp)),
        ) {
            StaticSceneBackdrop(
                plan = active.plan,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
