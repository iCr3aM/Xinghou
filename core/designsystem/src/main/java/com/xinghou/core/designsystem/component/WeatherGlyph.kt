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
    val radius = size.minDimension * 0.30f
    val topLeft = Offset(size.width * 0.5f - radius, size.height * 0.5f - radius)
    drawArc(
        color = MoonColor.copy(alpha = 0.18f),
        startAngle = 70f,
        sweepAngle = 250f,
        useCenter = false,
        topLeft = topLeft,
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(width = radius * 0.86f, cap = StrokeCap.Round),
    )
    drawArc(
        color = MoonColor,
        startAngle = 72f,
        sweepAngle = 248f,
        useCenter = false,
        topLeft = topLeft,
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(width = radius * 0.62f, cap = StrokeCap.Round),
    )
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
