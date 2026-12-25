package com.xinghou.core.designsystem.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** 统一的按压缩放反馈：代理到 [rememberPressScaleAnimatable]，与 [xinghouClickable] 共用同一弹簧与触觉口径。 */
@Composable
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    val scale = rememberPressScaleAnimatable(interactionSource, pressedScale, enabled = true)
    return this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
