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
import com.xinghou.core.designsystem.theme.tokens.GlyphTokens
import com.xinghou.core.model.AdviceIcon
import kotlin.math.cos
import kotlin.math.sin

/**
 * 生活建议线性图标家族：24 网格、统一 1.75 圆头圆角细线、光学居中、去掉重复刻度与装饰点；
 * 采用静态精致造型（无循环动效），由统一的描边与端点规范保证 14 个图标观感一致。
 */
@Composable
fun AdviceGlyph(
    icon: AdviceIcon,
    modifier: Modifier = Modifier,
    color: Color = GlyphTokens.TextPrimary.copy(alpha = 0.90f),
) {
    GlyphCanvas(modifier = modifier) {
        drawAdviceGlyph(icon, color)
    }
}

private fun DrawScope.drawAdviceGlyph(icon: AdviceIcon, color: Color) {
    val stroke = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (icon) {
        AdviceIcon.SUIT -> {
            drawCircle(color, radius = 2.9f, center = Offset(12f, 6.4f), style = stroke)
            val shoulders = Path().apply {
                moveTo(5.9f, 19.6f)
                quadraticTo(6.4f, 12.6f, 12f, 12.6f)
                quadraticTo(17.6f, 12.6f, 18.1f, 19.6f)
            }
            drawPath(shoulders, color, style = stroke)
            drawLine(
                color = color.copy(alpha = 0.58f),
                start = Offset(12f, 13.6f),
                end = Offset(12f, 18.8f),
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
            drawPath(check, color.copy(alpha = 0.86f), style = stroke)
        }
        AdviceIcon.SUN -> {
            drawCircle(color, radius = 4.0f, center = Offset(12f, 12f), style = stroke)
            repeat(8) { index ->
                val a = Math.toRadians((index * 45).toDouble())
                val c = cos(a).toFloat()
                val s = sin(a).toFloat()
                drawLine(
                    color = color,
                    start = Offset(12f + c * 6.6f, 12f + s * 6.6f),
                    end = Offset(12f + c * 9.0f, 12f + s * 9.0f),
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
            drawLine(
                color = color.copy(alpha = 0.80f),
                start = Offset(12f, 15.4f),
                end = Offset(12f, 8.2f),
                strokeWidth = GlyphSpec.StrokeEmphasis,
                cap = StrokeCap.Round,
            )
        }
        AdviceIcon.WIND -> {
            val top = Path().apply {
                moveTo(3.8f, 8.2f)
                lineTo(13.2f, 8.2f)
                cubicTo(15f, 8.2f, 16f, 6.6f, 15f, 5.2f)
                cubicTo(14.2f, 4.1f, 12.4f, 4.4f, 12.2f, 5.9f)
            }
            val mid = Path().apply {
                moveTo(3.8f, 12f)
                lineTo(17.8f, 12f)
                cubicTo(19.8f, 12f, 20.4f, 9.6f, 18.9f, 8.5f)
                cubicTo(17.8f, 7.7f, 16.2f, 8.3f, 16.2f, 9.7f)
            }
            val bottom = Path().apply {
                moveTo(3.8f, 15.8f)
                lineTo(12.6f, 15.8f)
                cubicTo(14.8f, 15.8f, 15.6f, 17.8f, 14.4f, 19.2f)
                cubicTo(13.4f, 20.3f, 11.6f, 19.9f, 11.4f, 18.4f)
            }
            drawPath(top, color, style = stroke)
            drawPath(mid, color, style = stroke)
            drawPath(bottom, color.copy(alpha = 0.88f), style = stroke)
        }
        AdviceIcon.DUST -> {
            val upper = Path().apply {
                moveTo(4.2f, 10.2f)
                cubicTo(8.2f, 7.8f, 12.4f, 12.6f, 16f, 10f)
                quadraticTo(18.2f, 8.8f, 20.2f, 10.2f)
            }
            val lower = Path().apply {
                moveTo(4.8f, 14.8f)
                cubicTo(8.6f, 12.6f, 12.8f, 17f, 16.4f, 14.6f)
                quadraticTo(18f, 13.6f, 19.4f, 14.8f)
            }
            drawPath(upper, color, style = stroke)
            drawPath(lower, color.copy(alpha = 0.82f), style = stroke)
            drawCircle(color.copy(alpha = 0.72f), radius = 0.9f, center = Offset(6.4f, 18.4f))
            drawCircle(color.copy(alpha = 0.60f), radius = 0.8f, center = Offset(17.8f, 6.8f))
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
            drawLine(
                color = color,
                start = Offset(12f, 15.8f),
                end = Offset(15.2f, 10.4f),
                strokeWidth = GlyphSpec.StrokePrimary,
                cap = StrokeCap.Round,
            )
            drawCircle(color, radius = 1.3f, center = Offset(12f, 15.8f))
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
            drawLine(
                color = color.copy(alpha = 0.46f),
                start = Offset(9.6f, 13.2f),
                end = Offset(9.0f, 15.4f),
                strokeWidth = GlyphSpec.StrokePrimary,
                cap = StrokeCap.Round,
            )
        }
        AdviceIcon.PULSE -> {
            val path = Path().apply {
                moveTo(2.8f, 12.4f)
                lineTo(7.4f, 12.4f)
                lineTo(9.8f, 7.6f)
                lineTo(13.2f, 17.2f)
                lineTo(15.6f, 12.4f)
                lineTo(21.2f, 12.4f)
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
            drawLine(
                color = color.copy(alpha = 0.86f),
                start = Offset(17.4f, 6.4f),
                end = Offset(20.2f, 6.4f),
                strokeWidth = GlyphSpec.StrokePrimary,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color.copy(alpha = 0.68f),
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
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(5.6f, 4.6f),
                size = Size(12.8f, 12.8f),
                style = stroke,
            )
            drawArc(
                color = color.copy(alpha = 0.82f),
                startAngle = 220f,
                sweepAngle = 100f,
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
            drawCircle(color, radius = 3.0f, center = Offset(12f, 12f), style = stroke)
            drawCircle(color, radius = 1.1f, center = Offset(12f, 12f))
        }
        AdviceIcon.EQUIPMENT -> {
            val path = Path()
            repeat(6) { index ->
                val a = Math.toRadians(60.0 * index - 30.0)
                val px = 12f + cos(a).toFloat() * 8f
                val py = 12f + sin(a).toFloat() * 8f
                if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, color, style = stroke)
            drawCircle(color, radius = 2.8f, center = Offset(12f, 12f), style = stroke)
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
            drawPath(bolt, color, style = stroke)
        }
    }
}
