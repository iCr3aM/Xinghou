package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/** 动效令牌 2.0：按压 / 过渡 / 内容 / 跟随 / 数字 / 图标循环分组，旧名保留委托。 */
object MotionTokens {
    object Feedback {
        val press = spring<Float>(dampingRatio = 0.86f, stiffness = 600f)
        val pressOut = spring<Float>(dampingRatio = 0.9f, stiffness = 520f)
        val toggle = spring<Float>(dampingRatio = 0.82f, stiffness = 520f)
    }

    object Transition {
        val pageIn = tween<Float>(320, easing = EasingEmphasized)
        val pageOut = tween<Float>(240, easing = EasingEmphasized)
        val sheetIn = spring<Float>(dampingRatio = 0.88f, stiffness = 360f)
        val sheetOut = spring<Float>(dampingRatio = 1f, stiffness = 460f)
        val color = tween<Color>(300, easing = EasingEffects)
        val splashReveal = tween<Float>(230, easing = androidx.compose.animation.core.LinearEasing)
        val firstFrame = tween<Float>(160)
        val cardPreview = tween<Float>(180, easing = EasingEffects)
        // 收拢时管理页绘于来源上方；列表首轮排版不能抢在共享容器之前把来源撤掉。
        val underCard = tween<Float>(80, delayMillis = 340, easing = EasingEffects)
        val retainSource = tween<Float>(150, delayMillis = 115, easing = EasingEffects)
        val heroExpand = spring<Float>(dampingRatio = 0.88f, stiffness = 174f)
        val heroCollapse = spring<Float>(dampingRatio = 0.90f, stiffness = 156f)
        val pageFade = tween<Float>(180, easing = EasingEffects)
        val background = tween<Float>(280, easing = EasingEffects)
    }

    object Content {
        val enter = tween<Float>(260, easing = EasingEmphasized)
        val exit = tween<Float>(180, easing = EasingEmphasized)
        // 位移进出场规格（slideIn/OutVertically 需要 IntOffset 维度）：与 enter/exit 同曲线同时长。
        val enterOffset = tween<IntOffset>(260, easing = EasingEmphasized)
        val exitOffset = tween<IntOffset>(180, easing = EasingEmphasized)
        val expand = spring<IntSize>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
        const val staggerStepMs = 28
        const val listStaggerMs = 20
    }

    object Follow {
        val forecastSnap = spring<Float>(dampingRatio = 1f, stiffness = 620f)
        val forecastEdgeReturn = spring<Float>(dampingRatio = 1f, stiffness = 1150f)
        val sheetReturn = spring<Float>(dampingRatio = 1f, stiffness = 720f)

        val snap = spring<Float>(
            dampingRatio = 0.84f,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = 0.001f,
        )
    }


    object Number {
        val roll = tween<Float>(260, easing = EasingEmphasized)
    }

    object IconLoop {
        const val weatherPeriodMs = 16_000
        const val metricPeriodMs = 12_000
    }

    val EasingEmphasized = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val EasingEffects = CubicBezierEasing(0.31f, 0.94f, 0.34f, 1f)

    // 旧名兼容委托：保留引用面，值与手感统一到 2.0 分组。
    val Press = Feedback.press
    val PressOut = Feedback.pressOut
    val SheetIn = Transition.sheetIn
    val SheetOut = Transition.sheetOut
    val PageFlip = Transition.pageIn
    val DockDot = Feedback.toggle
    val Enter = Content.enter
    val Exit = Content.exit
    val StateChange = tween<Float>(180, easing = EasingEffects)
    val PressOverlay = tween<Float>(120, easing = EasingEffects)
    val NumberRoll = Number.roll
    val SheetExit = Transition.pageOut
}
