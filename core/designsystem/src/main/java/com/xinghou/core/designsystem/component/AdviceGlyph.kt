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
import com.xinghou.core.model.AdviceIcon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val AdviceTau = (2.0 * PI).toFloat()

/**
 * 生活建议线性图标家族：24 网格、统一 1.75 圆头圆角细线、去掉重复刻度与装饰点；
 * 相位 0 时与静态完整外观一致，循环相位驱动各图标按语义做克制的微动效（呼吸 / 流动 / 指针微摆 / 瞳孔缩放）。
 */
@Composable
fun AdviceGlyph(
    icon: AdviceIcon,
    modifier: Modifier = Modifier,
    color: Color = GlyphTokens.TextPrimary.copy(alpha = 0.90f),
    phase: () -> Float = { 0f },
    phaseOrdinal: Int = icon.ordinal,
) {
    GlyphCanvas(modifier = modifier) {
        val localPhase = { glyphPhaseOffset(phase(), phaseOrdinal) }
        val p = localPhase()
        val wave = sin(AdviceTau * p)
        val bob = wave * 0.45f
        val breath = 1f + 0.014f * wave
        withTransform({
            translate(left = 0f, top = bob)
            scale(scaleX = breath, scaleY = breath, pivot = Offset(12f, 12f))
        }) {
            drawAdviceGlyph(icon, color, wave)
        }
    }
}

private fun DrawScope.drawAdviceGlyph(icon: AdviceIcon, color: Color, wave: Float) {
    val stroke = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (icon) {
        AdviceIcon.SUIT -> {
            drawCircle(color, radius = 3.0f, center = Offset(12f, 6.6f), style = stroke)
            val shoulders = Path().apply {
                moveTo(6.2f, 19.4f)
                quadraticTo(6.8f, 12.8f, 12f, 12.8f)
                quadraticTo(17.2f, 12.8f, 17.8f, 19.4f)
            }
            drawPath(shoulders, color, style = stroke)
            // 拉链/门襟随呼吸微移，让正装图标在循环中可感知但不抖动
            drawLine(
                color = color.copy(alpha = 0.55f),
                start = Offset(12f, 13.6f + 0.25f * wave),
                end = Offset(12f, 18.6f + 0.25f * wave),
                strokeWidth = GlyphSpec.StrokePrimary,
                cap = StrokeCap.Round,
            )
        }
        AdviceIcon.SHIELD -> {
            val shield = Path().apply {
                moveTo(12f, 3.2f)
                lineTo(18f, 5.9f)
                lineTo(18f, 12.2f)
                quadraticTo(18f, 17.6f, 12f, 20.8f)
                quadraticTo(6f, 17.6f, 6f, 12.2f)
                lineTo(6f, 5.9f)
                close()
            }
            drawPath(shield, color, style = stroke)
            val check = Path().apply {
                moveTo(9.4f, 12.2f)
                lineTo(11.5f, 14.6f)
                lineTo(15f, 9.8f)
            }
            drawPath(check, color.copy(alpha = 0.75f + 0.25f * (0.5f + 0.5f * wave)), style = stroke)
        }
        AdviceIcon.SUN -> {
            drawCircle(color, radius = 4.0f, center = Offset(12f, 12f), style = stroke)
            val rayEnd = 9.0f + 0.6f * wave
            repeat(8) { index ->
                val a = Math.toRadians((index * 45).toDouble())
                val c = cos(a).toFloat()
                val s = sin(a).toFloat()
                drawLine(
                    color = color,
                    start = Offset(12f + c * 6.5f, 12f + s * 6.5f),
                    end = Offset(12f + c * rayEnd, 12f + s * rayEnd),
                    strokeWidth = GlyphSpec.StrokePrimary,
                    cap = StrokeCap.Round,
                )
            }
        }
        AdviceIcon.THERMO -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(10.2f, 3.2f),
                size = Size(3.6f, 12.2f),
                cornerRadius = CornerRadius(1.8f, 1.8f),
                style = stroke,
            )
            drawCircle(color, radius = 3.2f, center = Offset(12f, 17.8f), style = stroke)
            // 水银柱随周期轻微升降，温度语义更直观
            val levelTop = 8.2f - 2.2f * wave
            drawLine(
                color = color.copy(alpha = 0.78f),
                start = Offset(12f, 15.4f),
                end = Offset(12f, levelTop),
                strokeWidth = GlyphSpec.StrokeEmphasis,
                cap = StrokeCap.Round,
            )
        }
        AdviceIcon.WIND -> {
            listOf(8.6f, 12f, 15.4f).forEachIndexed { index, y ->
                val shift = wave * 0.7f
                val startX = 3.8f + index * 0.8f + shift
                val endX = 16.2f + index * 0.8f + shift
                drawLine(color, Offset(startX, y), Offset(endX, y), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawArc(
                    color = color,
                    startAngle = 270f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(endX - 2.2f, y - 2.2f),
                    size = Size(4.4f, 4.4f),
                    style = stroke,
                )
            }
        }
        AdviceIcon.DUST -> {
            val shift = wave * 0.7f
            listOf(10.2f, 14.8f).forEachIndexed { index, y ->
                val flow = Path().apply {
                    moveTo(4.6f + shift, y)
                    cubicTo(8.4f + shift, y - 2.4f, 12.6f + shift, y + 2.4f, 16.2f + shift, y - 0.2f)
                    quadraticTo(18.2f + shift, y - 1.4f, 19.4f + shift, y + 0.2f)
                }
                drawPath(flow, color.copy(alpha = 0.92f - index * 0.18f), style = stroke)
            }
            drawCircle(color.copy(alpha = 0.8f), radius = 1.0f, center = Offset(6.4f + shift * 0.6f, 18.4f))
            drawCircle(color.copy(alpha = 0.6f), radius = 0.9f, center = Offset(17.6f + shift * 0.6f, 7.2f))
        }
        AdviceIcon.PRESSURE -> {
            drawArc(
                color = color,
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(4f, 5.4f),
                size = Size(16f, 16f),
                style = stroke,
            )
            rotate(degrees = wave * 3f, pivot = Offset(12f, 16.2f)) {
                drawLine(color, Offset(12f, 16.2f), Offset(15.4f, 10.4f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
            drawCircle(color, radius = 1.3f, center = Offset(12f, 16.2f))
        }
        AdviceIcon.WATER -> {
            val drop = Path().apply {
                moveTo(12f, 3.2f)
                cubicTo(16.8f, 9.8f, 17.8f, 13.6f, 16f, 16.8f)
                cubicTo(14.2f, 20.4f, 9.8f, 20.4f, 8f, 16.8f)
                cubicTo(6.2f, 13.6f, 7.2f, 9.8f, 12f, 3.2f)
                close()
            }
            drawPath(drop, color, style = stroke)
            val highlight = 0.35f + 0.15f * wave
            drawLine(
                color = color.copy(alpha = highlight),
                start = Offset(9.6f, 13.2f),
                end = Offset(9.0f, 15.4f),
                strokeWidth = GlyphSpec.StrokePrimary,
                cap = StrokeCap.Round,
            )
        }
        AdviceIcon.PULSE -> {
            val shift = wave * 0.5f
            val path = Path().apply {
                moveTo(2.8f + shift, 12.4f)
                lineTo(7.4f + shift, 12.4f)
                lineTo(9.8f + shift, 7.6f)
                lineTo(13.2f + shift, 17.2f)
                lineTo(15.6f + shift, 12.4f)
                lineTo(21.2f + shift, 12.4f)
            }
            drawPath(path, color, style = stroke)
        }
        AdviceIcon.SLEEP -> {
            drawArc(
                color = color,
                startAngle = 70f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = Offset(4.6f, 4.0f),
                size = Size(14.6f, 15.6f),
                style = Stroke(width = GlyphSpec.StrokeEmphasis, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            val twinkle = 0.55f + 0.45f * (0.5f + 0.5f * wave)
            drawLine(
                color = color.copy(alpha = twinkle),
                start = Offset(17.4f, 6.4f),
                end = Offset(20.2f, 6.4f),
                strokeWidth = GlyphSpec.StrokePrimary,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color.copy(alpha = twinkle * 0.8f),
                start = Offset(18.8f, 8.4f),
                end = Offset(20.8f, 8.4f),
                strokeWidth = GlyphSpec.StrokePrimary,
                cap = StrokeCap.Round,
            )
        }
        AdviceIcon.SIGNAL -> {
            drawLine(color, Offset(12f, 20.4f), Offset(12f, 11.4f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawCircle(color, radius = 1.7f, center = Offset(12f, 10.8f))
            drawArc(
                color = color,
                startAngle = 205f,
                sweepAngle = 130f + 10f * wave,
                useCenter = false,
                topLeft = Offset(5.6f, 4.6f),
                size = Size(12.8f, 12.8f),
                style = stroke,
            )
            drawArc(
                color = color.copy(alpha = 0.8f),
                startAngle = 220f,
                sweepAngle = 100f + 8f * wave,
                useCenter = false,
                topLeft = Offset(8.4f, 7.4f),
                size = Size(7.2f, 7.2f),
                style = stroke,
            )
        }
        AdviceIcon.OBSERVE -> {
            val outline = Path().apply {
                moveTo(2.8f, 12f)
                quadraticTo(12f, 4.6f, 21.2f, 12f)
                quadraticTo(12f, 19.4f, 2.8f, 12f)
            }
            drawPath(outline, color, style = stroke)
            drawCircle(color, radius = 3.0f + 0.35f * wave, center = Offset(12f, 12f), style = stroke)
            drawCircle(color, radius = 1.1f, center = Offset(12f, 12f))
        }
        AdviceIcon.EQUIPMENT -> {
            val r = 8.0f
            rotate(degrees = wave * 3f, pivot = Offset(12f, 12f)) {
                val path = Path()
                repeat(6) { index ->
                    val a = Math.toRadians(60.0 * index - 30.0)
                    val px = 12f + cos(a).toFloat() * r
                    val py = 12f + sin(a).toFloat() * r
                    if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path, color, style = stroke)
                drawCircle(color, radius = 2.8f, center = Offset(12f, 12f), style = stroke)
            }
        }
        AdviceIcon.STORM -> {
            val bolt = Path().apply {
                moveTo(13.2f, 2.8f)
                lineTo(7.4f, 12.8f)
                lineTo(11.8f, 12.8f)
                lineTo(10.2f, 21.2f)
                lineTo(17f, 10.8f)
                lineTo(12.4f, 10.8f)
                close()
            }
            withTransform({
                translate(left = 0.18f * wave, top = 0.30f * wave)
            }) {
                drawPath(bolt, color, style = stroke)
            }
        }
    }
}
