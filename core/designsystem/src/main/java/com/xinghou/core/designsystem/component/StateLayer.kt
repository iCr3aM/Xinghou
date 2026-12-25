package com.xinghou.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.MotionTokens

/**
 * 统一按压缩放实现：弹簧 Animatable 驱动 graphicsLayer 缩放，关闭动效时静态无缩放；
 * 触觉只在按压起点触发一次。供 [xinghouClickable] 与 [pressScale] 共用。
 */
@Composable
internal fun rememberPressScaleAnimatable(
    interaction: MutableInteractionSource,
    pressedScale: Float,
    enabled: Boolean = true,
): Animatable<Float, AnimationVector1D> {
    val pressed by interaction.collectIsPressedAsState()
    val motionEnabled = LocalMotionEnabled.current
    val haptics = rememberHaptics()
    val scale = remember { Animatable(1f) }
    var pressHapticSent by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, motionEnabled, enabled) {
        if (pressed && enabled) {
            if (!pressHapticSent) {
                pressHapticSent = true
                haptics.press()
            }
            if (motionEnabled) {
                scale.animateTo(pressedScale, MotionTokens.Feedback.press)
            } else {
                scale.snapTo(1f)
            }
        } else {
            pressHapticSent = false
            if (motionEnabled) {
                scale.animateTo(1f, MotionTokens.Feedback.pressOut)
            } else {
                scale.snapTo(1f)
            }
        }
    }
    return scale
}

/**
 * 统一可点击修饰符：按压缩放 + 轻触感 + 语义 Role；供所有按钮 / 卡片使用。
 * 关闭动效时静态无缩放，仍保留默认点击语义与按压起点轻触感。
 */
fun Modifier.xinghouClickable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    role: Role = Role.Button,
    contentDescription: String? = null,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScaleAnimatable(interaction, pressedScale, enabled)
    this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .semantics {
            this.role = role
            if (!contentDescription.isNullOrBlank()) this.contentDescription = contentDescription
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = {
                if (enabled) onClick()
            },
        )
}
