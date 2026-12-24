package com.xinghou.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

/**
 * 统一可点击修饰符：按压缩放 + 轻触感 + 语义 Role；供所有按钮 / 卡片使用。
 * 关闭动效时仍保留默认点击语义与触感轻点。
 */
fun Modifier.xinghouClickable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    role: Role = Role.Button,
    contentDescription: String? = null,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motion = com.xinghou.core.designsystem.theme.LocalMotionEnabled.current
    val haptics = rememberHaptics()
    val scale = if (pressed && motion && enabled) pressedScale else 1f
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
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
                if (enabled) {
                    haptics.press()
                    onClick()
                }
            },
        )
}
