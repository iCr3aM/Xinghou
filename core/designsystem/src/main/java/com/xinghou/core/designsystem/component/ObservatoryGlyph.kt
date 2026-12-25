package com.xinghou.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

enum class ObservatoryIcon {
    LIST, PLUS, SEARCH, CLOSE, BACK, CHEVRON_DOWN, LOCATE, RESTORE, WIND, VISIBILITY, DROP, SUN, PRESSURE,
}

/** 统一 24 网格观测台操作符号：1.75 描边、圆头圆角，颜色随语义文字色。 */
@Composable
fun ObservatoryGlyph(
    icon: ObservatoryIcon,
    modifier: Modifier = Modifier,
    color: Color = LocalGlyphColors(),
) {
    GlyphCanvas(modifier = modifier) {
        drawObservatoryIcon(icon, color)
    }
}

@Composable
private fun LocalGlyphColors(): Color = com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors.current.inkSecondary

private fun DrawScope.drawObservatoryIcon(icon: ObservatoryIcon, color: Color) {
    val stroke = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * 24f, y * 24f)
    when (icon) {
        ObservatoryIcon.LIST -> {
            listOf(0.30f, 0.50f, 0.70f).forEach { y ->
                drawLine(color, p(0.20f, y), p(0.38f, y), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawLine(color, p(0.50f, y), p(0.80f, y), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
        }
        ObservatoryIcon.PLUS -> {
            drawLine(color, p(0.50f, 0.20f), p(0.50f, 0.80f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawLine(color, p(0.20f, 0.50f), p(0.80f, 0.50f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
        }
        ObservatoryIcon.SEARCH -> {
            drawCircle(color, radius = 24f * 0.24f, center = p(0.44f, 0.44f), style = stroke)
            drawLine(color, p(0.62f, 0.62f), p(0.80f, 0.80f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
        }
        ObservatoryIcon.CLOSE -> {
            drawLine(color, p(0.26f, 0.26f), p(0.74f, 0.74f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawLine(color, p(0.74f, 0.26f), p(0.26f, 0.74f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
        }
        ObservatoryIcon.BACK -> {
            drawLine(color, p(0.62f, 0.22f), p(0.34f, 0.50f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawLine(color, p(0.34f, 0.50f), p(0.62f, 0.78f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
        }
        ObservatoryIcon.CHEVRON_DOWN -> {
            drawLine(color, p(0.28f, 0.40f), p(0.50f, 0.62f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawLine(color, p(0.50f, 0.62f), p(0.72f, 0.40f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
        }
        ObservatoryIcon.LOCATE -> {
            drawCircle(color, radius = 24f * 0.20f, center = p(0.50f, 0.50f), style = stroke)
            drawCircle(color, radius = 24f * 0.045f, center = p(0.50f, 0.50f))
            drawLine(color, p(0.50f, 0.14f), p(0.50f, 0.30f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawLine(color, p(0.50f, 0.70f), p(0.50f, 0.86f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawLine(color, p(0.14f, 0.50f), p(0.30f, 0.50f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawLine(color, p(0.70f, 0.50f), p(0.86f, 0.50f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
        }
        ObservatoryIcon.RESTORE -> {
            drawArc(color, startAngle = 40f, sweepAngle = 280f, useCenter = false,
                topLeft = Offset(24f * 0.22f, 24f * 0.22f),
                size = Size(24f * 0.56f, 24f * 0.56f), style = stroke)
            drawLine(color, p(0.66f, 0.18f), p(0.76f, 0.34f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawLine(color, p(0.76f, 0.34f), p(0.58f, 0.38f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
        }
        ObservatoryIcon.WIND -> {
            drawLine(color, p(0.16f, 0.36f), p(0.62f, 0.36f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawArc(color, startAngle = -90f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(24f * 0.52f, 24f * 0.18f),
                size = Size(24f * 0.24f, 24f * 0.22f), style = stroke)
            drawLine(color, p(0.16f, 0.52f), p(0.76f, 0.52f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawLine(color, p(0.16f, 0.68f), p(0.54f, 0.68f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
        }
        ObservatoryIcon.VISIBILITY -> {
            val path = Path().apply {
                moveTo(24f * 0.12f, 24f * 0.50f)
                quadraticTo(24f * 0.50f, 24f * 0.16f, 24f * 0.88f, 24f * 0.50f)
                quadraticTo(24f * 0.50f, 24f * 0.84f, 24f * 0.12f, 24f * 0.50f)
            }
            drawPath(path, color, style = stroke)
            drawCircle(color, radius = 24f * 0.10f, center = p(0.50f, 0.50f), style = stroke)
        }
        ObservatoryIcon.DROP -> {
            val path = Path().apply {
                moveTo(24f * 0.50f, 24f * 0.16f)
                quadraticTo(24f * 0.78f, 24f * 0.52f, 24f * 0.50f, 24f * 0.82f)
                quadraticTo(24f * 0.22f, 24f * 0.52f, 24f * 0.50f, 24f * 0.16f)
            }
            drawPath(path, color, style = stroke)
        }
        ObservatoryIcon.SUN -> {
            drawCircle(color, radius = 24f * 0.17f, center = p(0.50f, 0.50f), style = stroke)
            for (index in 0 until 8) {
                val a = Math.toRadians(index * 45.0)
                val c = Math.cos(a).toFloat()
                val s = Math.sin(a).toFloat()
                drawLine(
                    color,
                    p(0.50f + c * 0.28f, 0.50f + s * 0.28f),
                    p(0.50f + c * 0.38f, 0.50f + s * 0.38f),
                    strokeWidth = GlyphSpec.StrokePrimary,
                    cap = StrokeCap.Round,
                )
            }
        }
        ObservatoryIcon.PRESSURE -> {
            drawArc(color, startAngle = 150f, sweepAngle = 240f, useCenter = false,
                topLeft = Offset(24f * 0.20f, 24f * 0.20f),
                size = Size(24f * 0.60f, 24f * 0.60f), style = stroke)
            drawLine(color, p(0.50f, 0.58f), p(0.64f, 0.38f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            drawCircle(color, radius = 24f * 0.04f, center = p(0.50f, 0.58f))
        }
    }
}
