package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.model.WeatherGlyphKind
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WeatherGlyph(
    kind: WeatherGlyphKind,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(24.dp)) {
        when (kind) {
            WeatherGlyphKind.SUN -> drawSun(Offset(size.width * 0.5f, size.height * 0.5f), size.minDimension * 0.22f)
            WeatherGlyphKind.MOON -> drawMoon()
            WeatherGlyphKind.CLOUD -> drawCloud(Offset(size.width * 0.5f, size.height * 0.55f), size.minDimension * 0.62f)
            WeatherGlyphKind.CLOUD_SUN -> {
                drawSun(Offset(size.width * 0.68f, size.height * 0.33f), size.minDimension * 0.16f)
                drawCloud(Offset(size.width * 0.45f, size.height * 0.60f), size.minDimension * 0.54f)
            }
            WeatherGlyphKind.DUST -> {
                drawCloud(Offset(size.width * 0.50f, size.height * 0.42f), size.minDimension * 0.55f, Color(0xFFD9A86C))
                drawLine(Color(0xCCD9A86C), Offset(size.width * 0.18f, size.height * 0.74f), Offset(size.width * 0.82f, size.height * 0.74f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(Color(0x99D9A86C), Offset(size.width * 0.28f, size.height * 0.86f), Offset(size.width * 0.72f, size.height * 0.86f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            WeatherGlyphKind.RAIN -> {
                drawCloud(Offset(size.width * 0.50f, size.height * 0.42f), size.minDimension * 0.54f)
                repeat(3) { index ->
                    val x = size.width * (0.32f + index * 0.18f)
                    drawLine(Color(0xFFADD8F5), Offset(x, size.height * 0.70f), Offset(x - size.width * 0.04f, size.height * 0.86f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            WeatherGlyphKind.SNOW -> {
                drawCloud(Offset(size.width * 0.50f, size.height * 0.40f), size.minDimension * 0.54f)
                repeat(3) { index ->
                    val x = size.width * (0.32f + index * 0.18f)
                    drawCircle(Color(0xFFE8ECF6), radius = 1.6.dp.toPx(), center = Offset(x, size.height * 0.78f))
                }
            }
        }
    }
}

private fun DrawScope.drawSun(center: Offset, radius: Float) {
    drawCircle(XinghouTokens.IconSun, radius = radius, center = center)
    repeat(8) { index ->
        val angle = Math.toRadians((index * 45).toDouble())
        val start = Offset(
            center.x + cos(angle).toFloat() * radius * 1.55f,
            center.y + sin(angle).toFloat() * radius * 1.55f,
        )
        val end = Offset(
            center.x + cos(angle).toFloat() * radius * 2.0f,
            center.y + sin(angle).toFloat() * radius * 2.0f,
        )
        drawLine(XinghouTokens.IconSun, start, end, strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawMoon() {
    val radius = size.minDimension * 0.30f
    drawArc(
        color = XinghouTokens.IconSun,
        startAngle = 72f,
        sweepAngle = 250f,
        useCenter = false,
        topLeft = Offset(size.width * 0.5f - radius, size.height * 0.5f - radius),
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(width = radius * 0.62f, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawCloud(
    center: Offset,
    width: Float,
    color: Color = XinghouTokens.IconCloud,
) {
    val radius = width * 0.22f
    drawCircle(color, radius = radius, center = Offset(center.x - width * 0.22f, center.y + radius * 0.25f))
    drawCircle(color, radius = radius * 1.15f, center = Offset(center.x, center.y - radius * 0.05f))
    drawCircle(color, radius = radius * 0.9f, center = Offset(center.x + width * 0.22f, center.y + radius * 0.20f))
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - width * 0.45f, center.y + radius * 0.25f),
        size = Size(width * 0.90f, radius * 1.05f),
        cornerRadius = CornerRadius(radius * 0.5f, radius * 0.5f),
    )
}