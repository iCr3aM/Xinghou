package com.xinghou.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.xinghou.core.designsystem.theme.tokens.GlyphTokens
import com.xinghou.core.model.PillKind
import kotlin.math.PI
import kotlin.math.sin

private const val MetricTau = (2.0 * PI).toFloat()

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
    MetricGlyphKind.WATER_PRESSURE -> GlyphTokens.MetricWater
    MetricGlyphKind.RADIATION -> GlyphTokens.MetricRadiation
    MetricGlyphKind.DUST -> GlyphTokens.MetricDust
    MetricGlyphKind.TEMPERATURE -> GlyphTokens.MetricTemperature
    MetricGlyphKind.AIR, MetricGlyphKind.WIND -> GlyphTokens.MetricAir
    else -> GlyphTokens.TextPrimary.copy(alpha = 0.86f)
}

/** 观测指标线性小图标：24 网格、统一 1.75 圆头圆角细线；相位 0 时与静态完整外观一致。 */
@Composable
fun MetricGlyph(
    kind: MetricGlyphKind,
    modifier: Modifier = Modifier,
    color: Color = GlyphTokens.TextPrimary.copy(alpha = 0.86f),
    phase: () -> Float = { 0f },
) {
    GlyphCanvas(modifier = modifier) {
        val localPhase = { glyphPhaseOffset(phase(), kind.ordinal) }
        val p = localPhase()
        val wave = sin(MetricTau * p)
        val bob = wave * 0.35f
        val breath = 1f + 0.018f * wave
        withTransform({
            translate(left = 0f, top = bob)
            scale(scaleX = breath, scaleY = breath, pivot = Offset(12f, 12f))
        }) {
            drawMetricGlyph(kind, color)
        }
    }
}

private fun DrawScope.drawMetricGlyph(kind: MetricGlyphKind, color: Color) {
        val stroke = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (kind) {
            MetricGlyphKind.SUNLIGHT -> {
                drawArc(
                    color = color,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(7.9f, 10.8f),
                    size = Size(8.2f, 8.2f),
                    style = stroke,
                )
                drawLine(color, Offset(3.4f, 14.9f), Offset(20.6f, 14.9f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                repeat(3) { index ->
                    val x = 7.2f + index * 4.8f
                    drawLine(color, Offset(x, 9.4f), Offset(x, 7.4f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                }
            }
            MetricGlyphKind.PRESSURE -> {
                drawArc(
                    color = color,
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(3.4f, 5.8f),
                    size = Size(17.3f, 17.3f),
                    style = stroke,
                )
                drawLine(color, Offset(12f, 15.8f), Offset(15.4f, 10.1f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawCircle(color, radius = 1.1f, center = Offset(12f, 15.8f))
            }
            MetricGlyphKind.PHENOMENON -> {
                drawCircle(color, radius = 3.1f, center = Offset(9.1f, 11.5f), style = stroke)
                drawCircle(color, radius = 4.1f, center = Offset(13.4f, 10.8f), style = stroke)
                drawLine(color, Offset(5.3f, 15.8f), Offset(18.7f, 15.8f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
            MetricGlyphKind.RADIATION -> {
                drawCircle(color, radius = 3.1f, center = Offset(12f, 12f), style = stroke)
                repeat(8) { index ->
                    val a = Math.toRadians((index * 45).toDouble())
                    val c = kotlin.math.cos(a).toFloat()
                    val s = kotlin.math.sin(a).toFloat()
                    drawLine(
                        color = color,
                        start = Offset(12f + c * 5.3f, 12f + s * 5.3f),
                        end = Offset(12f + c * 7.2f, 12f + s * 7.2f),
                        strokeWidth = GlyphSpec.StrokePrimary,
                        cap = StrokeCap.Round,
                    )
                }
                drawArc(
                    color = color.copy(alpha = 0.55f),
                    startAngle = -60f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(2.9f, 2.9f),
                    size = Size(18.2f, 18.2f),
                    style = stroke,
                )
            }
            MetricGlyphKind.VISIBILITY -> {
                val path = Path().apply {
                    moveTo(2.4f, 12f)
                    quadraticTo(12f, 3.4f, 21.6f, 12f)
                    quadraticTo(12f, 20.6f, 2.4f, 12f)
                }
                drawPath(path, color, style = stroke)
                drawCircle(color, radius = 3.1f, center = Offset(12f, 12f), style = stroke)
            }
            MetricGlyphKind.WIND -> {
                listOf(8.2f, 12f, 15.8f).forEachIndexed { index, y ->
                    val startX = 3.4f + index * 1.2f
                    val endX = 16.8f + index * 1.4f
                    drawLine(color, Offset(startX, y), Offset(endX, y), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                    drawArc(
                        color = color,
                        startAngle = 270f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(endX - 2.4f, y - 2.4f),
                        size = Size(4.8f, 4.8f),
                        style = stroke,
                    )
                }
            }
            MetricGlyphKind.WATER_PRESSURE -> {
                val wave = Path().apply {
                    moveTo(2.4f, 15.8f)
                    quadraticTo(6.7f, 12f, 11f, 15.8f)
                    quadraticTo(15.4f, 19.7f, 21.6f, 14.9f)
                }
                drawPath(wave, color, style = stroke)
                drawLine(color, Offset(12f, 3.4f), Offset(12f, 12f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawLine(color, Offset(9.1f, 9.1f), Offset(12f, 12.5f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawLine(color, Offset(14.9f, 9.1f), Offset(12f, 12.5f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
            MetricGlyphKind.DUST -> {
                repeat(3) { index ->
                    val y = 8.2f + index * 3.8f
                    drawLine(
                        color = color,
                        start = Offset(3.8f + index * 1.2f, y),
                        end = Offset(20.2f - index * 1.2f, y),
                        strokeWidth = GlyphSpec.StrokePrimary,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(color, radius = 1.1f, center = Offset(16.8f, 6.7f))
                drawCircle(color, radius = 1.1f, center = Offset(7.2f, 18.7f))
            }
            MetricGlyphKind.TEMPERATURE -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(10.1f, 2.9f),
                    size = Size(3.8f, 12.5f),
                    cornerRadius = CornerRadius(1.9f, 1.9f),
                    style = stroke,
                )
                drawCircle(color, radius = 3.1f, center = Offset(12f, 17.3f), style = stroke)
                drawLine(color, Offset(12f, 6.7f), Offset(12f, 14.9f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
            MetricGlyphKind.AIR -> {
                rotate(degrees = -18f, pivot = Offset(12f, 12f)) {
                    drawOval(
                        color = color,
                        topLeft = Offset(3.4f, 6.7f),
                        size = Size(17.3f, 10.6f),
                        style = stroke,
                    )
                    drawLine(color, Offset(4.3f, 12.5f), Offset(19.7f, 11.5f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                }
                drawLine(color, Offset(13.9f, 19.2f), Offset(19.2f, 19.2f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
        }
}
