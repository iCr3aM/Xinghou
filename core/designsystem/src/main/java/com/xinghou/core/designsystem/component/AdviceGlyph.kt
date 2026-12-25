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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.xinghou.core.designsystem.theme.tokens.GlyphTokens
import com.xinghou.core.model.AdviceIcon
import kotlin.math.PI
import kotlin.math.sin

private const val AdviceTau = (2.0 * PI).toFloat()

/** 生活建议线性图标家族：24 网格、统一 1.75 圆头圆角细线；相位 0 时与静态完整外观一致。 */
@Composable
fun AdviceGlyph(
    icon: AdviceIcon,
    modifier: Modifier = Modifier,
    color: Color = GlyphTokens.TextPrimary.copy(alpha = 0.90f),
    phase: () -> Float = { 0f },
) {
    GlyphCanvas(modifier = modifier) {
        val localPhase = { glyphPhaseOffset(phase(), icon.ordinal) }
        val p = localPhase()
        val wave = sin(AdviceTau * p)
        val bob = wave * 0.55f
        val breath = 1f + 0.015f * wave
        withTransform({
            translate(left = 0f, top = bob)
            scale(scaleX = breath, scaleY = breath, pivot = Offset(12f, 12f))
        }) {
            drawAdviceGlyph(icon, color)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAdviceGlyph(icon: AdviceIcon, color: Color) {
        val stroke = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (icon) {
            AdviceIcon.SUIT -> {
                drawCircle(color, radius = 3.6f, center = Offset(12f, 6.6f), style = stroke)
                val path = Path().apply {
                    moveTo(5.6f, 19.2f)
                    quadraticTo(6.2f, 12.4f, 12f, 12.4f)
                    quadraticTo(17.8f, 12.4f, 18.4f, 19.2f)
                }
                drawPath(path, color, style = stroke)
                drawLine(color, Offset(8.6f, 19.2f), Offset(15.4f, 19.2f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
            AdviceIcon.SHIELD -> {
                val path = Path().apply {
                    moveTo(12f, 2.8f)
                    lineTo(18.7f, 5.7f)
                    lineTo(17.8f, 13.4f)
                    quadraticTo(16.3f, 18.7f, 12f, 21.6f)
                    quadraticTo(7.7f, 18.7f, 6.2f, 13.4f)
                    lineTo(5.3f, 5.7f)
                    close()
                }
                drawPath(path, color, style = stroke)
                drawLine(color, Offset(9.1f, 12f), Offset(11.5f, 14.9f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawLine(color, Offset(11.5f, 14.9f), Offset(15.4f, 9.1f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
            AdviceIcon.SUN -> {
                drawCircle(color, radius = 4.1f, center = Offset(12f, 12f), style = stroke)
                repeat(8) { index ->
                    val a = Math.toRadians((index * 45).toDouble())
                    val c = kotlin.math.cos(a).toFloat()
                    val s = kotlin.math.sin(a).toFloat()
                    drawLine(
                        color = color,
                        start = Offset(12f + c * 6.7f, 12f + s * 6.7f),
                        end = Offset(12f + c * 9.4f, 12f + s * 9.4f),
                        strokeWidth = GlyphSpec.StrokePrimary,
                        cap = StrokeCap.Round,
                    )
                }
            }
            AdviceIcon.THERMO -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(10.1f, 2.4f),
                    size = Size(3.8f, 13.0f),
                    cornerRadius = CornerRadius(1.9f, 1.9f),
                    style = stroke,
                )
                drawCircle(color, radius = 3.4f, center = Offset(12f, 17.8f), style = stroke)
                drawLine(color, Offset(12f, 6.7f), Offset(12f, 15.4f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawLine(color, Offset(14.9f, 5.3f), Offset(16.8f, 5.3f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawLine(color, Offset(14.9f, 8.6f), Offset(16.3f, 8.6f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
            AdviceIcon.WIND -> {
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
            AdviceIcon.DUST -> {
                val spiral = Path().apply {
                    moveTo(4.8f, 13.4f)
                    cubicTo(8.2f, 8.2f, 15.8f, 7.2f, 19.2f, 11.5f)
                    cubicTo(21.6f, 14.9f, 15.8f, 17.3f, 11.5f, 15.4f)
                    cubicTo(8.6f, 13.9f, 11f, 10.6f, 14.4f, 12f)
                }
                drawPath(spiral, color, style = stroke)
                drawCircle(color, radius = 1.0f, center = Offset(5.8f, 18.7f))
                drawCircle(color, radius = 0.9f, center = Offset(18.7f, 18.7f))
                drawCircle(color, radius = 0.9f, center = Offset(8.6f, 5.3f))
            }
            AdviceIcon.PRESSURE -> {
                drawArc(
                    color = color,
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(3.4f, 5.3f),
                    size = Size(17.3f, 17.3f),
                    style = stroke,
                )
                drawLine(color, Offset(12f, 16.3f), Offset(15.8f, 9.6f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawCircle(color, radius = 1.2f, center = Offset(12f, 16.3f))
                drawLine(color, Offset(5.8f, 19.7f), Offset(18.2f, 19.7f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
            AdviceIcon.WATER -> {
                val drop = Path().apply {
                    moveTo(12f, 2.9f)
                    cubicTo(17.3f, 10.1f, 18.2f, 13.9f, 16.3f, 17.3f)
                    cubicTo(14.4f, 21.1f, 9.6f, 21.1f, 7.7f, 17.3f)
                    cubicTo(5.8f, 13.9f, 6.7f, 10.1f, 12f, 2.9f)
                    close()
                }
                drawPath(drop, color, style = stroke)
                drawArc(
                    color = color.copy(alpha = 0.55f),
                    startAngle = 120f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = Offset(9.1f, 12.5f),
                    size = Size(5.3f, 5.3f),
                    style = stroke,
                )
            }
            AdviceIcon.PULSE -> {
                val path = Path().apply {
                    moveTo(2.4f, 13f)
                    lineTo(7.7f, 13f)
                    lineTo(10.1f, 7.2f)
                    lineTo(13.4f, 17.8f)
                    lineTo(15.8f, 12f)
                    lineTo(21.6f, 12f)
                }
                drawPath(path, color, style = stroke)
            }
            AdviceIcon.SLEEP -> {
                drawArc(
                    color = color,
                    startAngle = 65f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(4.3f, 3.8f),
                    size = Size(15.4f, 16.3f),
                    style = Stroke(width = GlyphSpec.StrokeEmphasis, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawLine(color, Offset(16.8f, 6.2f), Offset(20.2f, 6.2f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawLine(color, Offset(18.7f, 8.2f), Offset(21.1f, 8.2f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
            AdviceIcon.SIGNAL -> {
                drawLine(color, Offset(12f, 20.6f), Offset(12f, 11f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawCircle(color, radius = 1.8f, center = Offset(12f, 10.6f))
                drawArc(
                    color = color,
                    startAngle = 205f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(5.3f, 4.3f),
                    size = Size(13.4f, 13.4f),
                    style = stroke,
                )
                drawArc(
                    color = color,
                    startAngle = 220f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(8.2f, 7.2f),
                    size = Size(7.7f, 7.7f),
                    style = stroke,
                )
            }
            AdviceIcon.OBSERVE -> {
                val path = Path().apply {
                    moveTo(2.4f, 12f)
                    quadraticTo(12f, 4.3f, 21.6f, 12f)
                    quadraticTo(12f, 19.7f, 2.4f, 12f)
                }
                drawPath(path, color, style = stroke)
                drawCircle(color, radius = 3.1f, center = Offset(12f, 12f), style = stroke)
            }
            AdviceIcon.EQUIPMENT -> {
                val r = 8.2f
                val path = Path()
                repeat(6) { index ->
                    val a = Math.toRadians(60.0 * index - 30.0)
                    val px = 12f + kotlin.math.cos(a).toFloat() * r
                    val py = 12f + kotlin.math.sin(a).toFloat() * r
                    if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path, color, style = stroke)
                drawCircle(color, radius = 3.1f, center = Offset(12f, 12f), style = stroke)
            }
            AdviceIcon.STORM -> {
                val bolt = Path().apply {
                    moveTo(13.4f, 2.4f)
                    lineTo(7.2f, 13f)
                    lineTo(12f, 13f)
                    lineTo(10.1f, 21.6f)
                    lineTo(17.3f, 10.6f)
                    lineTo(12.5f, 10.6f)
                    close()
                }
                drawPath(bolt, color, style = stroke)
            }
        }
}
