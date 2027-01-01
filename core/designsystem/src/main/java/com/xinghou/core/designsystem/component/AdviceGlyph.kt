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
    val accent = when (icon) {
        AdviceIcon.THERMO, AdviceIcon.PULSE -> Color(0xFFFF9281)
        AdviceIcon.SUN, AdviceIcon.EQUIPMENT, AdviceIcon.STORM -> Color(0xFFFFC463)
        AdviceIcon.SLEEP, AdviceIcon.OBSERVE -> Color(0xFFC0A2FF)
        AdviceIcon.WATER, AdviceIcon.SIGNAL, AdviceIcon.PRESSURE, AdviceIcon.SUIT -> Color(0xFF71C4FF)
        AdviceIcon.WIND, AdviceIcon.SHIELD, AdviceIcon.DUST -> Color(0xFF5BE4BE)
    }.copy(alpha = color.alpha)
    val wash = accent.copy(alpha = color.alpha * 0.19f)
    fun contour(ink: Color = color, fill: Boolean = false, shape: Path.() -> Unit) {
        val path = Path().apply(shape)
        if (fill) drawPath(path, wash)
        drawPath(path, ink, style = stroke)
    }
    fun line(x: Float, y: Float, u: Float, v: Float, ink: Color = accent) =
        drawLine(ink, Offset(x, y), Offset(u, v), GlyphSpec.StrokePrimary, StrokeCap.Round)

    when (icon) {
        AdviceIcon.SUIT -> {
            contour(fill = true) {
                moveTo(8f, 3.5f); lineTo(16f, 3.5f); lineTo(20f, 7f); lineTo(21f, 17.5f)
                lineTo(17f, 18f); lineTo(17f, 20.5f); lineTo(7f, 20.5f); lineTo(7f, 18f)
                lineTo(3f, 17.5f); lineTo(4f, 7f); close()
            }
            line(7f, 18f, 7f, 11f, color); line(17f, 18f, 17f, 11f, color)
            contour(accent) { moveTo(8f, 4f); lineTo(12f, 8f); lineTo(16f, 4f) }
            line(12f, 8f, 12f, 20f)
        }
        AdviceIcon.SHIELD -> {
            contour(fill = true) {
                moveTo(12f, 2.8f); quadraticTo(16f, 5.3f, 19.4f, 5.7f)
                lineTo(19.4f, 11f); quadraticTo(19.4f, 17.4f, 12f, 21.2f)
                quadraticTo(4.6f, 17.4f, 4.6f, 11f); lineTo(4.6f, 5.7f)
                quadraticTo(8f, 5.3f, 12f, 2.8f); close()
            }
            contour(accent) { moveTo(8.5f, 11.8f); lineTo(11f, 14.4f); lineTo(15.8f, 9.6f) }
        }
        AdviceIcon.SUN -> {
            drawCircle(wash, 4.6f, Offset(12f, 12f))
            drawCircle(color, 4.6f, Offset(12f, 12f), style = stroke)
            repeat(8) {
                val a = it * Math.PI / 4
                val x = cos(a).toFloat()
                val y = sin(a).toFloat()
                line(12f + 7.4f * x, 12f + 7.4f * y, 12f + 9.4f * x, 12f + 9.4f * y)
            }
        }
        AdviceIcon.THERMO -> {
            contour(fill = true) {
                moveTo(7f, 13.4f); lineTo(7f, 6f); cubicTo(7f, 2f, 13f, 2f, 13f, 6f)
                lineTo(13f, 13.4f); cubicTo(16.5f, 16.4f, 14.1f, 21f, 10f, 21f)
                cubicTo(5.9f, 21f, 3.5f, 16.4f, 7f, 13.4f); close()
            }
            line(10f, 9.5f, 10f, 16.5f); drawCircle(accent, 1.8f, Offset(10f, 16.5f))
            line(16.6f, 6f, 19.3f, 6f, color); line(16.6f, 10.4f, 18f, 10.4f, color)
        }
        AdviceIcon.WIND -> {
            contour {
                moveTo(4f, 8f); lineTo(10f, 8f); cubicTo(14f, 8f, 12.3f, 1.5f, 8.7f, 4.3f)
                moveTo(5.5f, 16f); lineTo(13f, 16f); cubicTo(17f, 16f, 15.3f, 22.5f, 11.7f, 19.7f)
            }
            contour(accent) {
                moveTo(2.8f, 12f); lineTo(18f, 12f); cubicTo(23.8f, 12f, 20.4f, 3.4f, 16.3f, 7.8f)
            }
        }
        AdviceIcon.DUST -> {
            contour {
                moveTo(5.5f, 9f); cubicTo(1f, 7f, 2f, 15f, 6f, 15.5f)
                moveTo(18.5f, 9f); cubicTo(23f, 7f, 22f, 15f, 18f, 15.5f)
            }
            contour(fill = true) {
                moveTo(5.5f, 7.4f); lineTo(12f, 4.8f); lineTo(18.5f, 7.4f); lineTo(18.5f, 13f)
                quadraticTo(18.5f, 17.3f, 12f, 19.5f); quadraticTo(5.5f, 17.3f, 5.5f, 13f); close()
            }
            line(9f, 10f, 15f, 10f); line(10f, 13.6f, 14f, 13.6f)
        }
        AdviceIcon.PRESSURE -> {
            drawArc(wash, 145f, 250f, true, Offset(3f, 4f), Size(18f, 18f))
            drawArc(color, 145f, 250f, false, Offset(3f, 4f), Size(18f, 18f), style = stroke)
            line(12f, 4f, 12f, 6f, color); line(5.6f, 6.6f, 7f, 8f, color)
            line(12f, 13f, 16.9f, 8.2f); drawCircle(accent, 1.9f, Offset(12f, 13f))
            line(8f, 19.5f, 16f, 19.5f, color)
        }
        AdviceIcon.WATER -> {
            contour(fill = true) {
                moveTo(12f, 2.6f); cubicTo(10f, 5.6f, 5f, 10.1f, 5f, 14f)
                cubicTo(5f, 23.4f, 19f, 23.4f, 19f, 14f)
                cubicTo(19f, 10.1f, 14f, 5.6f, 12f, 2.6f); close()
            }
            contour(accent) { moveTo(8.8f, 14f); quadraticTo(8.8f, 16.8f, 11.6f, 17.2f) }
        }
        AdviceIcon.PULSE -> {
            contour(fill = true) {
                moveTo(12f, 7f); cubicTo(6f, -1f, -5f, 9f, 12f, 20.6f)
                cubicTo(29f, 9f, 18f, -1f, 12f, 7f); close()
            }
            contour(accent) {
                moveTo(6.7f, 12.4f); lineTo(9.4f, 12.4f); lineTo(11f, 9.5f)
                lineTo(13f, 15f); lineTo(14.6f, 12.4f); lineTo(17.3f, 12.4f)
            }
        }
        AdviceIcon.SLEEP -> {
            contour(fill = true) {
                moveTo(10f, 3.4f); cubicTo(6.7f, 11.3f, 13.3f, 17.1f, 20.6f, 14.3f)
                cubicTo(18.6f, 22.4f, 7.3f, 23.1f, 4f, 15.1f)
                quadraticTo(1f, 6.8f, 10f, 3.4f); close()
            }
            contour(accent) { moveTo(14.6f, 4.4f); lineTo(19.5f, 4.4f); lineTo(14.6f, 9.4f); lineTo(19.5f, 9.4f) }
        }
        AdviceIcon.SIGNAL -> {
            for (radius in listOf(5.4f, 9.2f)) {
                val origin = Offset(12f - radius, 10.8f - radius)
                val area = Size(radius * 2, radius * 2)
                for (angle in listOf(-44f, 136f)) drawArc(color, angle, 88f, false, origin, area, style = stroke)
            }
            line(12f, 11f, 12f, 20f); drawCircle(accent, 2.3f, Offset(12f, 10.8f))
            line(9f, 20f, 15f, 20f, color)
        }
        AdviceIcon.OBSERVE -> {
            contour(fill = true) {
                moveTo(2.5f, 12f); quadraticTo(12f, -1.5f, 21.5f, 12f)
                quadraticTo(12f, 25.5f, 2.5f, 12f); close()
            }
            drawCircle(accent, 3.2f, Offset(12f, 12f), style = stroke)
            drawCircle(color, 1f, Offset(13.2f, 10.6f))
        }
        AdviceIcon.EQUIPMENT -> {
            contour { moveTo(8.5f, 7.5f); lineTo(9f, 4f); lineTo(15f, 4f); lineTo(15.5f, 7.5f) }
            drawRoundRect(wash, Offset(3f, 7.5f), Size(18f, 12f), CornerRadius(2.4f))
            drawRoundRect(color, Offset(3f, 7.5f), Size(18f, 12f), CornerRadius(2.4f), style = stroke)
            line(3f, 12.5f, 21f, 12.5f, color)
            line(8f, 11f, 8f, 14.4f); line(16f, 11f, 16f, 14.4f)
        }
        AdviceIcon.STORM -> {
            contour(fill = true) {
                moveTo(6f, 15f); cubicTo(1.8f, 15f, 1.6f, 8.9f, 6f, 8.3f)
                cubicTo(7.6f, 1.7f, 16.8f, 1.7f, 18.1f, 8.3f)
                cubicTo(22.4f, 9f, 22.1f, 15f, 18f, 15f)
            }
            contour(accent) { moveTo(13f, 10.3f); lineTo(9f, 15.6f); lineTo(14.8f, 15.6f); lineTo(11f, 21f) }
        }
    }
}
