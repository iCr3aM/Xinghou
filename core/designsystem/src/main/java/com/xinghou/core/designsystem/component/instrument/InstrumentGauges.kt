package com.xinghou.core.designsystem.component.instrument

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import kotlin.math.cos
import kotlin.math.sin

/** 地平线弧：日照 / 周期 / 相位。 */
@Composable
fun HorizonArc(
    fraction: Float,
    modifier: Modifier = Modifier,
    description: String,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.size(48.dp).semantics { contentDescription = description }) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        val rect = Size(w * 0.86f, h * 0.72f)
        drawArc(colors.hairlineStrong, 180f, 180f, false, Offset(w * 0.07f, h * 0.17f), rect, style = stroke)
        val t = fraction.coerceIn(0f, 1f)
        val angle = Math.toRadians(180.0 + 180.0 * t)
        val cx = w * 0.5f + rect.width * 0.5f * cos(angle).toFloat()
        val cy = h * 0.17f + rect.height * 0.5f + rect.height * 0.5f * sin(angle).toFloat()
        drawCircle(colors.dataRangeHot, radius = 3.2.dp.toPx(), center = Offset(cx, cy))
        drawLine(colors.hairline, Offset(w * 0.12f, h * 0.78f), Offset(w * 0.88f, h * 0.78f), strokeWidth = 1.dp.toPx())
    }
}

/** 半圆仪表：气压 / 概率。 */
@Composable
fun ArcGauge(
    fraction: Float,
    modifier: Modifier = Modifier,
    description: String,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.size(48.dp).semantics { contentDescription = description }) {
        val w = size.width
        val stroke = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
        val arcSize = Size(w * 0.78f, w * 0.78f)
        val left = Offset(w * 0.11f, w * 0.16f)
        drawArc(colors.hairlineStrong, 160f, 220f, false, left, arcSize, style = stroke)
        val t = fraction.coerceIn(0f, 1f)
        drawArc(colors.accentFunctional, 160f, 220f * t, false, left, arcSize, style = stroke)
        val angle = Math.toRadians(160.0 + 220.0 * t)
        val cx = left.x + arcSize.width * 0.5f + arcSize.width * 0.5f * cos(angle).toFloat()
        val cy = left.y + arcSize.height * 0.5f + arcSize.height * 0.5f * sin(angle).toFloat()
        drawCircle(colors.inkPrimary, radius = 2.4.dp.toPx(), center = Offset(cx, cy))
    }
}

/** 罗盘：风向。无方向时调用方不渲染。 */
@Composable
fun CompassDial(
    directionDeg: Int?,
    modifier: Modifier = Modifier,
    description: String,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.size(48.dp).semantics { contentDescription = description }) {
        val w = size.width
        val c = Offset(w * 0.5f, w * 0.5f)
        val r = w * 0.38f
        drawCircle(colors.hairlineStrong, radius = r, center = c, style = Stroke(width = 2.dp.toPx()))
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val inner = if (i % 2 == 0) r * 0.82f else r * 0.9f
            drawLine(
                colors.hairlineStrong,
                Offset(c.x + cos(a).toFloat() * inner, c.y + sin(a).toFloat() * inner),
                Offset(c.x + cos(a).toFloat() * r, c.y + sin(a).toFloat() * r),
                strokeWidth = 1.2.dp.toPx(),
            )
        }
        if (directionDeg != null) {
            val a = Math.toRadians(directionDeg - 90.0)
            val tip = Offset(c.x + cos(a).toFloat() * r * 0.62f, c.y + sin(a).toFloat() * r * 0.62f)
            val left = Math.toRadians(directionDeg - 90.0 + 150.0)
            val right = Math.toRadians(directionDeg - 90.0 - 150.0)
            val path = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(c.x + cos(left).toFloat() * r * 0.32f, c.y + sin(left).toFloat() * r * 0.32f)
                lineTo(c.x + cos(right).toFloat() * r * 0.32f, c.y + sin(right).toFloat() * r * 0.32f)
                close()
            }
            drawPath(path, colors.accentFunctional)
        }
        drawCircle(colors.inkPrimary, radius = 1.8.dp.toPx(), center = c)
    }
}

/** 区间 / 分段轨：能见度、辐射、活动等级。 */
@Composable
fun ScaleTrack(
    fraction: Float,
    modifier: Modifier = Modifier,
    description: String,
    segments: Int = 5,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.size(width = 112.dp, height = 24.dp).semantics { contentDescription = description }) {
        val w = size.width
        val h = size.height
        val trackH = 4.dp.toPx()
        val gap = 3.dp.toPx()
        val segW = (w - gap * (segments - 1)) / segments
        val activeSegments = (fraction.coerceIn(0f, 1f) * segments).let { if (it <= 0f) 0 else kotlin.math.ceil(it.toDouble()).toInt() }
        for (i in 0 until segments) {
            val left = i * (segW + gap)
            val color = if (i < activeSegments) colors.accentFunctional else colors.hairlineStrong
            drawRoundRect(
                color = color,
                topLeft = Offset(left, h * 0.5f - trackH * 0.5f),
                size = Size(segW, trackH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH * 0.5f),
            )
        }
        val markerX = (w * fraction.coerceIn(0f, 1f)).coerceIn(3.dp.toPx(), w - 3.dp.toPx())
        drawLine(colors.inkPrimary, Offset(markerX, h * 0.16f), Offset(markerX, h * 0.84f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
    }
}

/** 温度范围轨：3 日卡与 15 日卡共用。 */
@Composable
fun RangeTrack(
    fraction: Float,
    modifier: Modifier = Modifier,
    description: String,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val w = size.width
        val h = size.height
        val trackH = 4.dp.toPx()
        val y = h * 0.5f
        drawRoundRect(
            color = colors.dataRangeTrack,
            topLeft = Offset(0f, y - trackH * 0.5f),
            size = Size(w, trackH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH * 0.5f),
        )
        val f = fraction.coerceIn(0f, 1f)
        drawRoundRect(
            color = colors.dataRangeHot,
            topLeft = Offset(w * 0.18f, y - trackH * 0.5f),
            size = Size(w * 0.56f * f.coerceAtLeast(0.2f), trackH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH * 0.5f),
        )
    }
}
