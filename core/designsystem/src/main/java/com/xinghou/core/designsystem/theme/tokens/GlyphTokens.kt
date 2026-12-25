package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** 第 3 层图形组件令牌：天气 / 指标 / 建议 Canvas 符号与吸顶栏专用，业务页面不直接引用。 */
object GlyphTokens {
    val TextPrimary = PrimitiveTokens.Ink1
    val AccentGreen = PrimitiveTokens.Aurora
    val AccentYellow = PrimitiveTokens.SignalNotice
    val AccentOrange = PrimitiveTokens.TempHot
    val IconSun = Color(0xFFF6C453)
    val IconCloud = Color(0xFFE8ECF6)
    val IconCloudShade = Color(0xFFC3CEE3)
    val IconSunHighlight = Color(0xFFFFE7A8)
    val IconDust = Color(0xFFD9A86C)
    val IconRain = Color(0xFFADD8F5)
    val MetricWater = Color(0xFF9AD4F0)
    val MetricRadiation = Color(0xFFF1D77D)
    val MetricDust = Color(0xFFE0B17A)
    val MetricTemperature = Color(0xFFF0B16E)
    val MetricAir = Color(0xFFCDE3A6)

    val GlyphStrokeThin = 1.2.dp
    val GlyphStroke = 1.4.dp
    val GlyphStrokeBold = 1.6.dp
    val GlyphStrokeHeavy = 1.8.dp
    val GlyphStrokeExtra = 2.2.dp
    val GlyphDotSmall = 1.2.dp
    val GlyphHalo = 3.0.dp
}

/** 吸顶栏控制层令牌。 */
object HeaderTokens {
    val BlurRadius = 28.dp
    val HeaderBlurTop = Color(0xF21B233E)
    val HeaderBlurMid = Color(0xD91D2541)
    val HeaderBlurBottom = Color(0x80151B35)
    val HeaderHazeTintAlpha = 0.85f
    val HeaderScrimOverlayTop = 0.45f
    val HeaderScrimOverlayMid = 0.40f
    val HeaderScrimOverlayBottom = 0.22f
    val TextPrimary = PrimitiveTokens.Ink1
    val TextSecondary = PrimitiveTokens.Ink2
    val Space0 = 0.dp
    val Space24 = 24.dp
    val TopBlurBarHeight = LayoutTokens.topBlurBarHeight
}
