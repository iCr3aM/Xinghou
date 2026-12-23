package com.xinghou.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 深色沉浸主色板，取自 docs/ui_reference/xiaomi_weather/09-12 四张参考截图
 * 的视觉采样与 token 归纳；不是小米官方色值。
 */
object XinghouTokens {
    val SceneFallbackTop = Color(0xFF141A2F)
    val SceneFallbackMid = Color(0xFF1A1F39)
    val SceneFallbackBottom = Color(0xFF171C32)

    val ContentTop = Color(0xFF1A213C)
    val ContentMid = Color(0xFF151B35)
    val ContentBottom = Color(0xFF0D1226)

    /** 参考图卡片为深蓝灰半透明，叠加在内容底色上。 */
    val CardTint = Color(0xB32A3152)
    val CardStroke = Color(0x1FFFFFFF)
    val PillTint = Color(0x24FFFFFF)
    val HeaderScrim = Color(0xDB1D2541)

    val TextPrimary = Color(0xF2FFFFFF)
    val TextSecondary = Color(0xB8FFFFFF)
    val TextTertiary = Color(0x80FFFFFF)

    val AccentGreen = Color(0xFFCDE3A6)
    val AccentYellow = Color(0xFFF1D77D)
    val AccentOrange = Color(0xFFF0B16E)
    val IconSun = Color(0xFFF6C453)
    val IconCloud = Color(0xFFE8ECF6)

    const val HeroHeightFraction = 0.54f
    val TopBlurBarHeight = 112.dp
    val BlurRadius = 28.dp
    val CardCorner = 28.dp
    val PageHorizontalPadding = 16.dp
    val DockHorizontalPadding = 16.dp
    val HeroTextInset = 24.dp
    val CardInnerPadding = 18.dp
    val CardSpacing = 12.dp
}

/** 统一字体层级：同层级元素同字号，避免逐项缩字造成一行内大小不一。 */
object XinghouType {
    val PageTitle = 20.sp
    val SheetTitle = 19.sp
    val SectionTitle = 15.sp
    val CardTitle = 16.sp
    val Body = 14.sp
    val Compact = 13.sp
    val Secondary = 12.sp
    val Micro = 11.sp
    val DetailValue = 28.sp
    val HeroStatus = 18.sp
}

/** 统一数字字形：等宽数字，避免温度变化导致宽度跳动。 */
val TabularNumbers = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")

val LocalMotionEnabled = staticCompositionLocalOf { true }

private val XinghouDarkColors = darkColorScheme(
    primary = XinghouTokens.AccentYellow,
    onPrimary = Color(0xFF1B1A15),
    background = XinghouTokens.ContentBottom,
    onBackground = XinghouTokens.TextPrimary,
    surface = Color(0xFF1E2547),
    onSurface = XinghouTokens.TextPrimary,
)

@Composable
fun XinghouTheme(
    motionEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalMotionEnabled provides motionEnabled) {
        MaterialTheme(
            colorScheme = XinghouDarkColors,
            typography = Typography(),
            content = content,
        )
    }
}