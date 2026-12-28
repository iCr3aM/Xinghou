package com.xinghou.core.designsystem.component

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import kotlinx.coroutines.CancellationException

/**
 * 预测返回手势进度（API 33+ / 系统支持时生效）：把系统返回进度以回调形式暴露给页面，
 * 用于直接驱动共享容器/背景转场；取消时回弹到 0，提交时推进到 1 后返回。
 */
@Composable
fun Modifier.predictiveBackDriven(
    enabled: Boolean = true,
    onBack: () -> Unit,
    onGestureStart: () -> Unit = {},
    onProgress: (Float) -> Unit = {},
    onCancel: () -> Unit = {},
    onCommit: () -> Unit = {},
    applyTransform: Boolean = true,
): Modifier {
    val progress = remember { Animatable(0f) }
    val motionEnabled = LocalMotionEnabled.current
    var gestureActive by remember { mutableStateOf(false) }
    PredictiveBackHandler(enabled = enabled) { events ->
        if (!gestureActive) {
            gestureActive = true
            onGestureStart()
        }
        try {
            events.collect { event ->
                val p = event.progress.coerceIn(0f, 1f)
                progress.snapTo(p)
                onProgress(p)
            }
        } catch (e: CancellationException) {
            if (motionEnabled) {
                progress.animateTo(0f, tween(MotionTokens.Transition.pageOut.durationMillis, easing = MotionTokens.EasingEmphasized)) {
                    onProgress(value)
                }
            } else {
                progress.snapTo(0f)
            }
            onProgress(0f)
            gestureActive = false
            onCancel()
            throw e
        }
        if (motionEnabled) {
            progress.animateTo(1f, tween(MotionTokens.Transition.pageOut.durationMillis, easing = MotionTokens.EasingEmphasized)) {
                onProgress(value)
            }
        } else {
            progress.snapTo(1f)
        }
        onProgress(1f)
        gestureActive = false
        onCommit()
        onBack()
    }
    return if (applyTransform) {
        graphicsLayer {
            // 进度只在 layer 阶段读取，预测返回手势期间不重组页面。
            val p = progress.value
            val scale = 1f - 0.04f * p
            scaleX = scale
            scaleY = scale
            alpha = 1f - 0.45f * p
            transformOrigin = TransformOrigin(0.5f, 0.5f)
        }
    } else {
        this
    }
}

/** 预测返回手势进度（E2）：跟手按返回进度缩放并淡出页面；取消时回弹，完成后调用 [onBack]。 */
@Composable
fun Modifier.predictiveBackPage(
    enabled: Boolean = true,
    onBack: () -> Unit,
): Modifier = predictiveBackDriven(enabled = enabled, onBack = onBack, applyTransform = true)
