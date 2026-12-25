package com.xinghou.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.PrimitiveTokens
import com.xinghou.core.designsystem.theme.tokens.xinghouColors

/** 减少动效默认值：设备未关闭动画时启用动效。 */
const val DefaultMotionEnabled: Boolean = true

val LocalMotionEnabled = staticCompositionLocalOf { DefaultMotionEnabled }

private val XinghouDarkColors = darkColorScheme(
    primary = PrimitiveTokens.Aurora,
    onPrimary = PrimitiveTokens.OnAurora,
    background = PrimitiveTokens.Void,
    onBackground = PrimitiveTokens.Ink1,
    surface = PrimitiveTokens.Obsidian,
    onSurface = PrimitiveTokens.Ink1,
)

@Composable
fun XinghouTheme(
    motionEnabled: Boolean = true,
    sceneAccent: Color? = null,
    content: @Composable () -> Unit,
) {
    val colors = xinghouColors(sceneAccent)
    val scheme = XinghouDarkColors.copy(
        primary = colors.accentFunctional,
        onPrimary = colors.onAccent,
        background = colors.canvas,
        onBackground = colors.inkPrimary,
        surface = colors.plate,
        onSurface = colors.inkPrimary,
    )
    CompositionLocalProvider(
        LocalMotionEnabled provides motionEnabled,
        LocalXinghouColors provides colors,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(),
            content = content,
        )
    }
}
