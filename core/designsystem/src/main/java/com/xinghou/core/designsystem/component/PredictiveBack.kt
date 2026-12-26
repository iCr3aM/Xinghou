package com.xinghou.core.designsystem.component

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import kotlinx.coroutines.CancellationException

/**
 * 预测返回手势进度（E2，API 33+ / 系统支持时生效）：
 * 跟手按返回进度缩放并淡出页面；取消时回弹，完成后调用 [onBack]。
 * 低版本系统无进度回调时退化为普通返回（进度为 1 时直接触发 [onBack]）。
 */
@Composable
fun Modifier.predictiveBackPage(
    enabled: Boolean = true,
    onBack: () -> Unit,
): Modifier {
    val progress = remember { Animatable(0f) }
    val motionEnabled = LocalMotionEnabled.current
    PredictiveBackHandler(enabled = enabled) { events ->
        try {
            events.collect { event ->
                progress.snapTo(event.progress.coerceIn(0f, 1f))
            }
        } catch (e: CancellationException) {
            if (motionEnabled) {
                progress.animateTo(0f, tween(MotionTokens.Transition.pageOut.durationMillis, easing = MotionTokens.EasingEmphasized))
            } else {
                progress.snapTo(0f)
            }
            throw e
        }
        progress.snapTo(0f)
        onBack()
    }
    val p = progress.value
    return this.graphicsLayer {
        val scale = 1f - 0.06f * p
        scaleX = scale
        scaleY = scale
        alpha = 1f - 0.25f * p
        transformOrigin = TransformOrigin(0.5f, 0.5f)
    }
}
