package com.xinghou.core.designsystem.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.xinghou.core.designsystem.theme.tokens.MotionTokens

/**
 * 统一动效封装：全应用唯一允许直接调用裸动画 API 的位置（另含 Sheet / 令牌 / 图标相位源）。
 * 关闭动效时统一退化为 snap 或直接渲染，不产生位移与缩放。
 */
@Composable
fun rememberMotionEnabled(): Boolean = LocalMotionEnabled.current

/** 纯函数：关闭动效返回 snap，开启时保留调用方给定的动画规格。 */
fun <T> motionSpec(enabled: Boolean, active: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
    if (enabled) active else snap()

@Composable
fun xinghouAnimateFloatAsState(
    targetValue: Float,
    animationSpec: FiniteAnimationSpec<Float> = MotionTokens.StateChange,
    label: String = "",
): State<Float> = animateFloatAsState(
    targetValue = targetValue,
    animationSpec = motionSpec(LocalMotionEnabled.current, animationSpec),
    label = label,
)

@Composable
fun xinghouAnimateColorAsState(
    targetValue: Color,
    animationSpec: FiniteAnimationSpec<Color> = MotionTokens.Transition.color,
    label: String = "",
): State<Color> = animateColorAsState(
    targetValue = targetValue,
    animationSpec = motionSpec(LocalMotionEnabled.current, animationSpec),
    label = label,
)

@Composable
fun xinghouAnimateDpAsState(
    targetValue: Dp,
    animationSpec: FiniteAnimationSpec<Dp> = tween(180, easing = MotionTokens.EasingEffects),
    label: String = "",
): State<Dp> = animateDpAsState(
    targetValue = targetValue,
    animationSpec = motionSpec(LocalMotionEnabled.current, animationSpec),
    label = label,
)

@Composable
fun MotionAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn(MotionTokens.Content.enter) + expandVertically(MotionTokens.Content.expand),
    exit: ExitTransition = fadeOut(MotionTokens.Content.exit) + shrinkVertically(MotionTokens.Content.expand),
    content: @Composable () -> Unit,
) {
    if (LocalMotionEnabled.current) {
        AnimatedVisibility(
            visible = visible,
            modifier = modifier,
            enter = enter,
            exit = exit,
        ) {
            content()
        }
    } else if (visible) {
        Box(modifier = modifier) { content() }
    }
}

@Composable
fun <T> MotionAnimatedContent(
    targetState: T,
    modifier: Modifier = Modifier,
    label: String = "",
    content: @Composable (T) -> Unit,
) {
    if (LocalMotionEnabled.current) {
        AnimatedContent(
            targetState = targetState,
            modifier = modifier,
            transitionSpec = {
                (fadeIn(MotionTokens.Content.enter) + slideInVertically(tween(260, easing = MotionTokens.EasingEmphasized)) { it / 4 })
                    .togetherWith(
                        fadeOut(MotionTokens.Content.exit) + slideOutVertically(tween(180, easing = MotionTokens.EasingEmphasized)) { -it / 4 },
                    )
                    // 显式禁用默认 SizeTransform(clip=true, spring)：文本/数值切换时容器高度
                    // 不做裁剪式弹簧变形，新旧内容重叠期不产生收缩裁切闪变。
                    .using(null)
            },
            label = label,
        ) { state ->
            content(state)
        }
    } else {
        Box(modifier = modifier) { content(targetState) }
    }
}

/** 列表项协作过渡：关闭动效时不注册 animateItem，直接返回空修饰符。 */
@Composable
fun LazyItemScope.xinghouAnimateItem(): Modifier =
    if (LocalMotionEnabled.current) Modifier.animateItem() else Modifier
