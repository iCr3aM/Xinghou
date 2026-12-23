package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.model.PillKind

enum class MetricGlyphKind {
    SUNLIGHT,
    PRESSURE,
    PHENOMENON,
    RADIATION,
    VISIBILITY,
    WIND,
    WATER_PRESSURE,
    DUST,
    TEMPERATURE,
    AIR,
}

fun metricKindForTitle(title: String): MetricGlyphKind = when {
    title.contains("日照") || title.contains("周期") -> MetricGlyphKind.SUNLIGHT
    title.contains("气压") || title.contains("大气") -> MetricGlyphKind.PRESSURE
    title.contains("辐射") || title.contains("紫外") -> MetricGlyphKind.RADIATION
    title.contains("现象") || title.contains("天气") -> MetricGlyphKind.PHENOMENON
    title.contains("水压") || title.contains("深海") -> MetricGlyphKind.WATER_PRESSURE
    else -> MetricGlyphKind.WIND
}

fun metricKindForPill(kind: PillKind): MetricGlyphKind = when (kind) {
    PillKind.AIR_QUALITY -> MetricGlyphKind.AIR
    PillKind.DUST -> MetricGlyphKind.DUST
    PillKind.RADIATION -> MetricGlyphKind.RADIATION
    PillKind.VISIBILITY -> MetricGlyphKind.VISIBILITY
    PillKind.WIND -> MetricGlyphKind.WIND
    PillKind.SUNLIGHT -> MetricGlyphKind.SUNLIGHT
    PillKind.TEMPERATURE -> MetricGlyphKind.TEMPERATURE
    PillKind.WATER_PRESSURE -> MetricGlyphKind.WATER_PRESSURE
}

fun metricAccent(kind: MetricGlyphKind): Color = when (kind) {
    MetricGlyphKind.WATER_PRESSURE -> XinghouTokens.MetricWater
    MetricGlyphKind.RADIATION -> XinghouTokens.MetricRadiation
    MetricGlyphKind.DUST -> XinghouTokens.MetricDust
    MetricGlyphKind.TEMPERATURE -> XinghouTokens.MetricTemperature
    MetricGlyphKind.AIR, MetricGlyphKind.WIND -> XinghouTokens.MetricAir
    else -> XinghouTokens.TextPrimary.copy(alpha = 0.86f)
}

/** 1.5dp 圆头线性小图标，用于风速、能见度、水压、辐射、气压、日照等指标。 */
@Composable
fun MetricGlyph(
    kind: MetricGlyphKind,
    modifier: Modifier = Modifier,
    color: Color = XinghouTokens.TextPrimary.copy(alpha = 0.86f),
) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        when (kind) {
            MetricGlyphKind.SUNLIGHT -> {
                val cx = w * 0.5f
                val cy = h * 0.62f
                val r = w * 0.17f
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                    style = stroke,
                )
                drawLine(color, Offset(w * 0.14f, cy), Offset(w * 0.86f, cy), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
                repeat(3) { i ->
                    val x = w * (0.30f + i * 0.20f)
                    drawLine(color, Offset(x, cy - r * 1.35f), Offset(x, cy - r * 1.85f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
                }
            }
            MetricGlyphKind.PRESSURE -> {
                // 弧形表盘 + 指针
                drawArc(
                    color = color,
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.14f, h * 0.24f),
                    size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.72f),
                    style = stroke,
                )
                drawLine(color, Offset(w * 0.5f, h * 0.66f), Offset(w * 0.64f, h * 0.42f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
                drawCircle(color, radius = XinghouTokens.GlyphStroke.toPx(), center = Offset(w * 0.5f, h * 0.66f))
            }
            MetricGlyphKind.PHENOMENON -> {
                drawCircle(color, radius = w * 0.13f, center = Offset(w * 0.38f, h * 0.48f), style = stroke)
                drawCircle(color, radius = w * 0.17f, center = Offset(w * 0.56f, h * 0.45f), style = stroke)
                drawLine(color, Offset(w * 0.22f, h * 0.66f), Offset(w * 0.78f, h * 0.66f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
            }
            MetricGlyphKind.RADIATION -> {
                // 小太阳 + 外弧屏蔽
                val cx = w * 0.5f
                val cy = h * 0.5f
                drawCircle(color, radius = w * 0.13f, center = Offset(cx, cy), style = stroke)
                repeat(8) { i ->
                    val a = Math.toRadians((i * 45).toDouble())
                    val c = kotlin.math.cos(a).toFloat()
                    val s = kotlin.math.sin(a).toFloat()
                    drawLine(
                        color,
                        Offset(cx + c * w * 0.22f, cy + s * w * 0.22f),
                        Offset(cx + c * w * 0.30f, cy + s * w * 0.30f),
                        strokeWidth = XinghouTokens.GlyphStrokeThin.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                drawArc(
                    color = color.copy(alpha = 0.55f),
                    startAngle = -60f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(w * 0.12f, h * 0.12f),
                    size = androidx.compose.ui.geometry.Size(w * 0.76f, h * 0.76f),
                    style = stroke,
                )
            }
            MetricGlyphKind.VISIBILITY -> {
                // 眼睛：上下弧 + 瞳孔
                val path = Path().apply {
                    moveTo(w * 0.10f, h * 0.5f)
                    quadraticTo(w * 0.5f, h * 0.14f, w * 0.90f, h * 0.5f)
                    quadraticTo(w * 0.5f, h * 0.86f, w * 0.10f, h * 0.5f)
                }
                drawPath(path, color, style = stroke)
                drawCircle(color, radius = w * 0.13f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
            }
            MetricGlyphKind.WIND -> {
                // 三条圆头风线，末端回卷
                val ys = listOf(0.32f, 0.5f, 0.68f)
                ys.forEachIndexed { i, fy ->
                    val startX = w * (0.12f + i * 0.06f)
                    val endX = w * (0.70f + i * 0.06f)
                    val y = h * fy
                    drawLine(color, Offset(startX, y), Offset(endX, y), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = color,
                        startAngle = 270f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(endX - w * 0.10f, y - h * 0.10f),
                        size = androidx.compose.ui.geometry.Size(w * 0.20f, h * 0.20f),
                        style = stroke,
                    )
                }
            }
            MetricGlyphKind.WATER_PRESSURE -> {
                val wave = Path().apply {
                    moveTo(w * 0.10f, h * 0.66f)
                    quadraticTo(w * 0.28f, h * 0.50f, w * 0.46f, h * 0.66f)
                    quadraticTo(w * 0.64f, h * 0.82f, w * 0.90f, h * 0.62f)
                }
                drawPath(wave, color, style = stroke)
                drawLine(color, Offset(w * 0.5f, h * 0.14f), Offset(w * 0.5f, h * 0.50f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.38f, h * 0.38f), Offset(w * 0.5f, h * 0.52f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.62f, h * 0.38f), Offset(w * 0.5f, h * 0.52f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
            }
            MetricGlyphKind.DUST -> {
                repeat(3) { i ->
                    val y = h * (0.34f + i * 0.16f)
                    drawLine(
                        color,
                        Offset(w * (0.16f + i * 0.05f), y),
                        Offset(w * (0.84f - i * 0.05f), y),
                        strokeWidth = XinghouTokens.GlyphStroke.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(color, radius = XinghouTokens.GlyphStrokeThin.toPx(), center = Offset(w * 0.70f, h * 0.28f))
                drawCircle(color, radius = XinghouTokens.GlyphStrokeThin.toPx(), center = Offset(w * 0.30f, h * 0.78f))
            }
            MetricGlyphKind.TEMPERATURE -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.42f, h * 0.12f),
                    size = androidx.compose.ui.geometry.Size(w * 0.16f, h * 0.52f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.08f, w * 0.08f),
                    style = stroke,
                )
                drawCircle(color, radius = w * 0.13f, center = Offset(w * 0.5f, h * 0.72f), style = stroke)
                drawLine(color, Offset(w * 0.5f, h * 0.28f), Offset(w * 0.5f, h * 0.62f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
            }
            MetricGlyphKind.AIR -> {
                rotate(degrees = -18f) {
                    drawOval(
                        color = color,
                        topLeft = Offset(w * 0.14f, h * 0.28f),
                        size = androidx.compose.ui.geometry.Size(w * 0.72f, h * 0.44f),
                        style = stroke,
                    )
                    drawLine(color, Offset(w * 0.18f, h * 0.52f), Offset(w * 0.82f, h * 0.48f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
                }
                drawLine(color, Offset(w * 0.58f, h * 0.80f), Offset(w * 0.80f, h * 0.80f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
            }
        }
    }
}
