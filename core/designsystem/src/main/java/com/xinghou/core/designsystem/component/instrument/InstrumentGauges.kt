package com.xinghou.core.designsystem.component.instrument

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import kotlin.math.cos
import kotlin.math.sin

/** 仪表统一框架：44dp 槽内四周留 6dp，线宽 2.4dp 圆头，游标半径 3dp。 */
private val FrameInset = 6.dp
private val StrokeWidth = 2.4.dp
private val CursorRadius = 3.dp
private val TrackHeight = 4.dp

private fun DrawScope.frameRect(): Rect {
    val inset = FrameInset.toPx()
    return Rect(inset, inset, size.width - inset, size.height - inset)
}

/** 地平线弧：日照 / 周期 / 相位；弧顶与基线均收口到统一框架，游标位于弧线上。 */
@Composable
fun HorizonArc(
    fraction: Float,
    modifier: Modifier = Modifier,
    description: String,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val rect = frameRect()
        val baseline = rect.bottom
        val radiusY = baseline - rect.top
        val center = Offset(rect.center.x, baseline)
        val arcSize = Size(rect.width, radiusY * 2f)
        val stroke = Stroke(width = StrokeWidth.toPx(), cap = StrokeCap.Round)
        drawArc(
            color = colors.hairlineStrong,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(rect.left, rect.top),
            size = arcSize,
            style = stroke,
        )
        val t = fraction.coerceIn(0f, 1f)
        val angle = Math.toRadians(180.0 + 180.0 * t)
        val cx = center.x + rect.width * 0.5f * cos(angle).toFloat()
        val cy = center.y + radiusY * sin(angle).toFloat()
        drawCircle(colors.dataRangeHot, radius = CursorRadius.toPx(), center = Offset(cx, cy))
        drawLine(
            color = colors.hairline,
            start = Offset(rect.left, baseline),
            end = Offset(rect.right, baseline),
            strokeWidth = 1.dp.toPx(),
        )
    }
}

/** 半圆仪表：观测面与温度等单值比例；与地平线弧共用同一框架与线宽。 */
@Composable
fun ArcGauge(
    fraction: Float,
    modifier: Modifier = Modifier,
    description: String,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val rect = frameRect()
        val baseline = rect.bottom
        val radiusY = baseline - rect.top
        val center = Offset(rect.center.x, baseline)
        val arcSize = Size(rect.width, radiusY * 2f)
        val topLeft = Offset(rect.left, rect.top)
        val stroke = Stroke(width = StrokeWidth.toPx(), cap = StrokeCap.Round)
        drawArc(colors.hairlineStrong, 180f, 180f, false, topLeft, arcSize, style = stroke)
        val t = fraction.coerceIn(0f, 1f)
        if (t > 0.01f) {
            drawArc(colors.accentFunctional, 180f, 180f * t, false, topLeft, arcSize, style = stroke)
        }
        val angle = Math.toRadians(180.0 + 180.0 * t)
        val cx = center.x + rect.width * 0.5f * cos(angle).toFloat()
        val cy = center.y + radiusY * sin(angle).toFloat()
        drawCircle(colors.inkPrimary, radius = CursorRadius.toPx(), center = Offset(cx, cy))
        drawLine(
            color = colors.hairline,
            start = Offset(rect.left, baseline),
            end = Offset(rect.right, baseline),
            strokeWidth = 1.dp.toPx(),
        )
    }
}

/** 罗盘 / 风场：外环、刻度与指针均收口到统一框架。 */
@Composable
fun CompassDial(
    directionDeg: Int?,
    modifier: Modifier = Modifier,
    description: String,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val rect = frameRect()
        val center = rect.center
        val rx = rect.width * 0.5f
        val ry = rect.height * 0.5f
        drawOval(
            color = colors.hairlineStrong,
            topLeft = Offset(rect.left, rect.top),
            size = Size(rect.width, rect.height),
            style = Stroke(width = StrokeWidth.toPx()),
        )
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val inner = if (i % 2 == 0) 0.82f else 0.9f
            drawLine(
                colors.hairlineStrong,
                Offset(center.x + cos(a).toFloat() * rx * inner, center.y + sin(a).toFloat() * ry * inner),
                Offset(center.x + cos(a).toFloat() * rx, center.y + sin(a).toFloat() * ry),
                strokeWidth = 1.2.dp.toPx(),
            )
        }
        if (directionDeg != null) {
            val a = Math.toRadians(directionDeg - 90.0)
            val tip = Offset(center.x + cos(a).toFloat() * rx * 0.62f, center.y + sin(a).toFloat() * ry * 0.62f)
            val left = Math.toRadians(directionDeg - 90.0 + 150.0)
            val right = Math.toRadians(directionDeg - 90.0 - 150.0)
            val path = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(center.x + cos(left).toFloat() * rx * 0.32f, center.y + sin(left).toFloat() * ry * 0.32f)
                lineTo(center.x + cos(right).toFloat() * rx * 0.32f, center.y + sin(right).toFloat() * ry * 0.32f)
                close()
            }
            drawPath(path, colors.accentFunctional)
        }
        drawCircle(colors.inkPrimary, radius = CursorRadius.toPx(), center = center)
    }
}

/** 区间 / 分段轨：能见度、辐射、活动等级；与仪表共用框架、轨高与游标半径。 */
@Composable
fun ScaleTrack(
    fraction: Float,
    modifier: Modifier = Modifier,
    description: String,
    segments: Int = 5,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val rect = frameRect()
        val trackH = TrackHeight.toPx()
        val gap = 4.dp.toPx()
        val count = segments.coerceAtLeast(1)
        val segW = (rect.width - gap * (count - 1)) / count
        val f = fraction.coerceIn(0f, 1f)
        val activeSegments = (f * count).let {
            if (it <= 0f) 0 else kotlin.math.ceil(it.toDouble()).toInt()
        }
        for (i in 0 until count) {
            val left = rect.left + i * (segW + gap)
            val color = if (i < activeSegments) colors.accentFunctional else colors.hairlineStrong
            drawRoundRect(
                color = color,
                topLeft = Offset(left, rect.center.y - trackH * 0.5f),
                size = Size(segW, trackH),
                cornerRadius = CornerRadius(trackH * 0.5f),
            )
        }
        val markerX = rect.left + rect.width * f
        drawCircle(colors.inkPrimary, radius = CursorRadius.toPx(), center = Offset(markerX, rect.center.y))
    }
}

/** 水平压力轨：低 / 标准 / 高三段与游标；与其余仪表共用框架、轨高与游标半径。 */
@Composable
fun PressureTrack(
    fraction: Float,
    modifier: Modifier = Modifier,
    description: String,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val rect = frameRect()
        val trackH = TrackHeight.toPx()
        val cy = rect.center.y
        drawRoundRect(
            color = colors.hairlineStrong,
            topLeft = Offset(rect.left, cy - trackH * 0.5f),
            size = Size(rect.width, trackH),
            cornerRadius = CornerRadius(trackH * 0.5f),
        )
        val f = fraction.coerceIn(0f, 1f)
        val cursorX = rect.left + rect.width * f
        val activeW = (cursorX - rect.left).coerceAtLeast(0f)
        if (activeW > 0.5f) {
            drawRoundRect(
                color = colors.accentFunctional,
                topLeft = Offset(rect.left, cy - trackH * 0.5f),
                size = Size(activeW.coerceAtLeast(trackH * 0.5f).coerceAtMost(rect.width), trackH),
                cornerRadius = CornerRadius(trackH * 0.5f),
            )
        }
        val cutW = 2.dp.toPx()
        for (i in 1..2) {
            val dx = rect.left + rect.width * i / 3f
            drawLine(
                color = colors.canvas,
                start = Offset(dx, cy - trackH * 0.5f - 1.dp.toPx()),
                end = Offset(dx, cy + trackH * 0.5f + 1.dp.toPx()),
                strokeWidth = cutW,
                cap = StrokeCap.Round,
            )
        }
        drawCircle(colors.inkPrimary, radius = CursorRadius.toPx(), center = Offset(cursorX, cy))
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
            cornerRadius = CornerRadius(trackH * 0.5f),
        )
        val f = fraction.coerceIn(0f, 1f)
        drawRoundRect(
            color = colors.dataRangeHot,
            topLeft = Offset(w * 0.18f, y - trackH * 0.5f),
            size = Size(w * 0.56f * f.coerceAtLeast(0.2f), trackH),
            cornerRadius = CornerRadius(trackH * 0.5f),
        )
    }
}
