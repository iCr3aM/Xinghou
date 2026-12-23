package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.model.WeatherGlyphKind
import kotlin.math.cos
import kotlin.math.sin

private val SunColor = XinghouTokens.IconSun
private val MoonColor = XinghouTokens.IconSun
private val CloudColor = XinghouTokens.IconCloud
private val CloudShade = XinghouTokens.IconCloudShade
private val DustColor = XinghouTokens.IconDust
private val RainColor = XinghouTokens.IconRain

/** 精简天气图标：小尺寸下依然清晰的圆润造型与克制配色。 */
@Composable
fun WeatherGlyph(
    kind: WeatherGlyphKind,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        when (kind) {
            WeatherGlyphKind.SUN -> drawSun(Offset(size.width * 0.5f, size.height * 0.5f), size.minDimension * 0.23f)
            WeatherGlyphKind.MOON -> drawMoon()
            WeatherGlyphKind.CLOUD -> drawCloud(Offset(size.width * 0.5f, size.height * 0.54f), size.minDimension * 0.64f)
            WeatherGlyphKind.CLOUD_SUN -> {
                drawSun(Offset(size.width * 0.68f, size.height * 0.32f), size.minDimension * 0.155f)
                drawCloud(Offset(size.width * 0.44f, size.height * 0.60f), size.minDimension * 0.56f)
            }
            WeatherGlyphKind.DUST -> drawDust(Offset(size.width * 0.5f, size.height * 0.5f), size.minDimension)
            WeatherGlyphKind.RAIN -> {
                drawCloud(Offset(size.width * 0.5f, size.height * 0.40f), size.minDimension * 0.54f)
                repeat(3) { index ->
                    val x = size.width * (0.31f + index * 0.19f)
                    drawLine(
                        color = RainColor,
                        start = Offset(x + size.width * 0.02f, size.height * 0.70f),
                        end = Offset(x - size.width * 0.03f, size.height * 0.86f),
                        strokeWidth = XinghouTokens.GlyphStrokeExtra.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            WeatherGlyphKind.SNOW -> {
                drawCloud(Offset(size.width * 0.5f, size.height * 0.38f), size.minDimension * 0.54f)
                repeat(3) { index ->
                    val x = size.width * (0.32f + index * 0.18f)
                    val y = size.height * (0.76f + (index % 2) * 0.07f)
                    drawCircle(XinghouTokens.IconCloud, radius = XinghouTokens.GlyphStrokeBold.toPx(), center = Offset(x, y))
                    drawCircle(XinghouTokens.IconCloud.copy(alpha = 0.4f), radius = XinghouTokens.GlyphHalo.toPx(), center = Offset(x, y))
                }
            }
            WeatherGlyphKind.FLARE -> drawFlare()
            WeatherGlyphKind.SHOCK -> drawShock()
            WeatherGlyphKind.MAGNETAR -> drawMagnetar()
            WeatherGlyphKind.IRON_RAIN -> {
                drawSun(Offset(size.width * 0.62f, size.height * 0.34f), size.minDimension * 0.16f)
                repeat(4) { index ->
                    val x = size.width * (0.25f + index * 0.16f)
                    val y = size.height * (0.55f + (index % 2) * 0.12f)
                    drawLine(DustColor, Offset(x, y), Offset(x - size.width * 0.04f, y + size.height * 0.16f), strokeWidth = XinghouTokens.GlyphStrokeExtra.toPx(), cap = StrokeCap.Round)
                }
            }
            WeatherGlyphKind.METHANE -> drawCloud(Offset(size.width * 0.5f, size.height * 0.48f), size.minDimension * 0.64f, color = XinghouTokens.MetricDust)
            WeatherGlyphKind.PLUME -> {
                drawCircle(XinghouTokens.AccentOrange, radius = size.minDimension * 0.22f, center = Offset(size.width * 0.5f, size.height * 0.72f))
                repeat(3) { index ->
                    val x = size.width * (0.36f + index * 0.14f)
                    drawLine(XinghouTokens.AccentYellow, Offset(x, size.height * 0.60f), Offset(x + (index - 1) * size.width * 0.06f, size.height * 0.16f), strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
                }
            }
            WeatherGlyphKind.GEYSER -> {
                repeat(3) { index ->
                    val x = size.width * (0.34f + index * 0.16f)
                    drawLine(RainColor, Offset(x, size.height * 0.78f), Offset(x + (index - 1) * size.width * 0.04f, size.height * 0.20f), strokeWidth = XinghouTokens.GlyphStrokeExtra.toPx(), cap = StrokeCap.Round)
                    drawCircle(RainColor.copy(alpha = 0.5f), radius = size.minDimension * 0.06f, center = Offset(x + (index - 1) * size.width * 0.04f, size.height * 0.18f))
                }
            }
            WeatherGlyphKind.LAVA -> {
                drawCircle(XinghouTokens.AccentOrange, radius = size.minDimension * 0.36f, center = Offset(size.width * 0.5f, size.height * 0.62f))
                drawCircle(XinghouTokens.AccentYellow, radius = size.minDimension * 0.20f, center = Offset(size.width * 0.48f, size.height * 0.56f))
                drawCircle(XinghouTokens.IconSunHighlight.copy(alpha = 0.8f), radius = size.minDimension * 0.10f, center = Offset(size.width * 0.44f, size.height * 0.48f))
            }
        }
    }
}

private fun DrawScope.drawSun(center: Offset, radius: Float) {
    drawCircle(SunColor.copy(alpha = 0.16f), radius = radius * 1.55f, center = center)
    drawCircle(SunColor, radius = radius, center = center)
    drawCircle(XinghouTokens.IconSunHighlight, radius = radius * 0.55f, center = Offset(center.x - radius * 0.18f, center.y - radius * 0.18f), alpha = 0.75f)
    repeat(8) { index ->
        val angle = Math.toRadians((index * 45).toDouble())
        val start = Offset(
            center.x + cos(angle).toFloat() * radius * 1.45f,
            center.y + sin(angle).toFloat() * radius * 1.45f,
        )
        val end = Offset(
            center.x + cos(angle).toFloat() * radius * 1.95f,
            center.y + sin(angle).toFloat() * radius * 1.95f,
        )
        drawLine(SunColor, start, end, strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawMoon() {
    val center = Offset(size.width * 0.5f, size.height * 0.5f)
    val radius = size.minDimension * 0.34f
    drawCircle(MoonColor.copy(alpha = 0.18f), radius = radius * 1.25f, center = center)
    // 饱满弯月：大圆减偏移圆，避免细弧看起来像字母 C
    val moon = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
    }
    val cut = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(center.x - radius * 0.35f, center.y - radius * 1.05f, center.x + radius * 1.45f, center.y + radius * 0.95f))
    }
    val crescent = Path().apply { op(moon, cut, androidx.compose.ui.graphics.PathOperation.Difference) }
    drawPath(crescent, MoonColor)
}

private fun DrawScope.drawFlare() {
    val center = Offset(size.width * 0.5f, size.height * 0.5f)
    drawSun(center, size.minDimension * 0.22f)
    drawCircle(XinghouTokens.AccentOrange.copy(alpha = 0.35f), radius = size.minDimension * 0.46f, center = center)
    repeat(6) { index ->
        val angle = Math.toRadians((index * 60 + 15).toDouble())
        val start = Offset(center.x + kotlin.math.cos(angle).toFloat() * size.minDimension * 0.32f, center.y + kotlin.math.sin(angle).toFloat() * size.minDimension * 0.32f)
        val end = Offset(center.x + kotlin.math.cos(angle).toFloat() * size.minDimension * 0.46f, center.y + kotlin.math.sin(angle).toFloat() * size.minDimension * 0.46f)
        drawLine(XinghouTokens.AccentYellow, start, end, strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawShock() {
    val center = Offset(size.width * 0.5f, size.height * 0.5f)
    repeat(3) { index ->
        val r = size.minDimension * (0.18f + index * 0.12f)
        drawCircle(
            color = if (index % 2 == 0) XinghouTokens.AccentOrange else XinghouTokens.AccentYellow,
            radius = r,
            center = center,
            alpha = 0.85f - index * 0.18f,
            style = Stroke(width = XinghouTokens.GlyphStrokeBold.toPx()),
        )
    }
    drawCircle(XinghouTokens.IconSunHighlight, radius = size.minDimension * 0.10f, center = center)
}

private fun DrawScope.drawMagnetar() {
    val center = Offset(size.width * 0.5f, size.height * 0.5f)
    drawCircle(XinghouTokens.IconRain, radius = size.minDimension * 0.14f, center = center)
    repeat(4) { index ->
        val r = size.minDimension * (0.24f + index * 0.07f)
        drawArc(
            color = XinghouTokens.IconRain.copy(alpha = 0.8f - index * 0.15f),
            startAngle = 200f + index * 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(center.x - r, center.y - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(width = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawCloud(
    center: Offset,
    width: Float,
    color: Color = CloudColor,
) {
    val radius = width * 0.22f
    drawCircle(CloudShade, radius = radius * 1.02f, center = Offset(center.x - width * 0.21f, center.y + radius * 0.32f))
    drawCircle(CloudShade, radius = radius * 1.10f, center = Offset(center.x + width * 0.02f, center.y + radius * 0.10f))
    drawCircle(CloudShade, radius = radius * 0.92f, center = Offset(center.x + width * 0.22f, center.y + radius * 0.28f))
    drawRoundRect(
        color = CloudShade,
        topLeft = Offset(center.x - width * 0.45f, center.y + radius * 0.30f),
        size = Size(width * 0.90f, radius * 1.02f),
        cornerRadius = CornerRadius(radius * 0.5f, radius * 0.5f),
    )
    drawCircle(color, radius = radius * 0.94f, center = Offset(center.x - width * 0.21f, center.y + radius * 0.24f))
    drawCircle(color, radius = radius * 1.04f, center = Offset(center.x + width * 0.02f, center.y + radius * 0.02f))
    drawCircle(color, radius = radius * 0.86f, center = Offset(center.x + width * 0.22f, center.y + radius * 0.20f))
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - width * 0.44f, center.y + radius * 0.22f),
        size = Size(width * 0.88f, radius * 0.94f),
        cornerRadius = CornerRadius(radius * 0.48f, radius * 0.48f),
    )
    // 顶部柔和高光
    drawRoundRect(
        color = Color.White.copy(alpha = 0.20f),
        topLeft = Offset(center.x - width * 0.24f, center.y - radius * 0.36f),
        size = Size(width * 0.34f, radius * 0.34f),
        cornerRadius = CornerRadius(radius * 0.34f, radius * 0.34f),
    )
}

private fun DrawScope.drawDust(center: Offset, minDim: Float) {
    // 朦胧日轮
    drawCircle(DustColor.copy(alpha = 0.20f), radius = minDim * 0.34f, center = Offset(center.x, center.y - minDim * 0.08f))
    drawCircle(DustColor.copy(alpha = 0.85f), radius = minDim * 0.19f, center = Offset(center.x, center.y - minDim * 0.08f))
    // 风沙流线
    val stroke = XinghouTokens.GlyphStrokeHeavy.toPx()
    repeat(3) { index ->
        val y = size.height * (0.58f + index * 0.13f)
        val inset = size.width * (0.16f + index * 0.06f)
        val path = Path().apply {
            moveTo(inset, y)
            cubicTo(
                size.width * 0.36f, y - size.height * 0.07f,
                size.width * 0.62f, y + size.height * 0.07f,
                size.width - inset, y,
            )
        }
        drawPath(
            path = path,
            color = DustColor.copy(alpha = (0.88f - index * 0.18f)),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
    drawCircle(DustColor.copy(alpha = 0.75f), radius = XinghouTokens.GlyphStrokeThin.toPx(), center = Offset(size.width * 0.26f, size.height * 0.36f))
    drawCircle(DustColor.copy(alpha = 0.55f), radius = XinghouTokens.GlyphDotSmall.toPx(), center = Offset(size.width * 0.74f, size.height * 0.42f))
}

/** 环境胶囊中的状态点颜色。 */
val XinghouGreen = XinghouTokens.AccentGreen
