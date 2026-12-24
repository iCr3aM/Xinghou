package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

enum class ObservatoryIcon {
    LIST, PLUS, SEARCH, CLOSE, BACK, CHEVRON_DOWN, LOCATE, RESTORE, WIND, VISIBILITY, DROP, SUN, PRESSURE,
}

/** 统一 24dp 观测台符号：1.75dp 描边、圆头圆角，颜色随语义文字色。 */
@Composable
fun ObservatoryGlyph(
    icon: ObservatoryIcon,
    modifier: Modifier = Modifier,
    color: Color = LocalGlyphColors(),
) {
    Canvas(modifier = modifier) {
        drawObservatoryIcon(icon, color)
    }
}

@Composable
private fun LocalGlyphColors(): Color = com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors.current.inkSecondary

private fun DrawScope.drawObservatoryIcon(icon: ObservatoryIcon, color: Color) {
    val w = size.minDimension
    val stroke = Stroke(width = w * 0.073f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * size.width, y * size.height)
    when (icon) {
        ObservatoryIcon.LIST -> {
            listOf(0.30f, 0.50f, 0.70f).forEach { y ->
                drawLine(color, p(0.20f, y), p(0.38f, y), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, p(0.50f, y), p(0.80f, y), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
        }
        ObservatoryIcon.PLUS -> {
            drawLine(color, p(0.50f, 0.20f), p(0.50f, 0.80f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, p(0.20f, 0.50f), p(0.80f, 0.50f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        ObservatoryIcon.SEARCH -> {
            drawCircle(color, radius = w * 0.24f, center = p(0.44f, 0.44f), style = stroke)
            drawLine(color, p(0.62f, 0.62f), p(0.80f, 0.80f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        ObservatoryIcon.CLOSE -> {
            drawLine(color, p(0.26f, 0.26f), p(0.74f, 0.74f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, p(0.74f, 0.26f), p(0.26f, 0.74f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        ObservatoryIcon.BACK -> {
            drawLine(color, p(0.62f, 0.22f), p(0.34f, 0.50f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, p(0.34f, 0.50f), p(0.62f, 0.78f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        ObservatoryIcon.CHEVRON_DOWN -> {
            drawLine(color, p(0.28f, 0.40f), p(0.50f, 0.62f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, p(0.50f, 0.62f), p(0.72f, 0.40f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        ObservatoryIcon.LOCATE -> {
            drawCircle(color, radius = w * 0.20f, center = p(0.50f, 0.50f), style = stroke)
            drawCircle(color, radius = w * 0.045f, center = p(0.50f, 0.50f))
            drawLine(color, p(0.50f, 0.14f), p(0.50f, 0.30f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, p(0.50f, 0.70f), p(0.50f, 0.86f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, p(0.14f, 0.50f), p(0.30f, 0.50f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, p(0.70f, 0.50f), p(0.86f, 0.50f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        ObservatoryIcon.RESTORE -> {
            drawArc(color, startAngle = 40f, sweepAngle = 280f, useCenter = false,
                topLeft = Offset(size.width * 0.22f, size.height * 0.22f),
                size = Size(size.width * 0.56f, size.height * 0.56f), style = stroke)
            drawLine(color, p(0.66f, 0.18f), p(0.76f, 0.34f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, p(0.76f, 0.34f), p(0.58f, 0.38f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        ObservatoryIcon.WIND -> {
            drawLine(color, p(0.16f, 0.36f), p(0.62f, 0.36f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawArc(color, startAngle = -90f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(size.width * 0.52f, size.height * 0.18f),
                size = Size(size.width * 0.24f, size.height * 0.22f), style = stroke)
            drawLine(color, p(0.16f, 0.52f), p(0.76f, 0.52f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, p(0.16f, 0.68f), p(0.54f, 0.68f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        ObservatoryIcon.VISIBILITY -> {
            val path = Path().apply {
                moveTo(size.width * 0.12f, size.height * 0.50f)
                quadraticTo(size.width * 0.50f, size.height * 0.16f, size.width * 0.88f, size.height * 0.50f)
                quadraticTo(size.width * 0.50f, size.height * 0.84f, size.width * 0.12f, size.height * 0.50f)
            }
            drawPath(path, color, style = stroke)
            drawCircle(color, radius = w * 0.10f, center = p(0.50f, 0.50f), style = stroke)
        }
        ObservatoryIcon.DROP -> {
            val path = Path().apply {
                moveTo(size.width * 0.50f, size.height * 0.16f)
                quadraticTo(size.width * 0.78f, size.height * 0.52f, size.width * 0.50f, size.height * 0.82f)
                quadraticTo(size.width * 0.22f, size.height * 0.52f, size.width * 0.50f, size.height * 0.16f)
            }
            drawPath(path, color, style = stroke)
        }
        ObservatoryIcon.SUN -> {
            drawCircle(color, radius = w * 0.17f, center = p(0.50f, 0.50f), style = stroke)
            for (i in 0 until 8) {
                val a = Math.toRadians(i * 45.0)
                val c = Math.cos(a).toFloat()
                val s = Math.sin(a).toFloat()
                drawLine(color, p(0.50f + c * 0.28f, 0.50f + s * 0.28f), p(0.50f + c * 0.38f, 0.50f + s * 0.38f),
                    strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
        }
        ObservatoryIcon.PRESSURE -> {
            drawArc(color, startAngle = 150f, sweepAngle = 240f, useCenter = false,
                topLeft = Offset(size.width * 0.20f, size.height * 0.20f),
                size = Size(size.width * 0.60f, size.height * 0.60f), style = stroke)
            drawLine(color, p(0.50f, 0.58f), p(0.64f, 0.38f), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawCircle(color, radius = w * 0.04f, center = p(0.50f, 0.58f))
        }
    }
}
