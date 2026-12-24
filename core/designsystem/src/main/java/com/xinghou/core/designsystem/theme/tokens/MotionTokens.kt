package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/** 动效令牌：弹簧 / 时长 / 曲线。 */
object MotionTokens {
    val Press = spring<Float>(dampingRatio = 0.85f, stiffness = 900f)
    val PressOut = spring<Float>(dampingRatio = 0.9f, stiffness = 700f)
    val SheetIn = spring<Float>(dampingRatio = 0.86f, stiffness = 320f)
    val SheetOut = spring<Float>(dampingRatio = 1.0f, stiffness = 460f)
    val PageFlip = spring<Float>(dampingRatio = 0.85f, stiffness = 320f)
    val DockDot = spring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)

    val EasingEmphasized = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val EasingEffects = CubicBezierEasing(0.31f, 0.94f, 0.34f, 1f)
    val Enter = tween<Float>(280, easing = EasingEmphasized)
    val Exit = tween<Float>(180, easing = EasingEmphasized)
    val StateChange = tween<Float>(180, easing = EasingEffects)
    val PressOverlay = tween<Float>(120, easing = EasingEffects)
    val NumberRoll = tween<Float>(220, easing = EasingEmphasized)
    val SheetExit = tween<Float>(240, easing = EasingEmphasized)
}
