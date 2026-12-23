package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.model.AdviceIcon

/** 生活建议专属线性图标家族：1.5dp 圆头线条，与参考的极简线性风格一致。 */
@Composable
fun AdviceGlyph(
    icon: AdviceIcon,
    modifier: Modifier = Modifier,
    color: Color = XinghouTokens.TextPrimary.copy(alpha = 0.90f),
) {
    Canvas(modifier = modifier) {
        val stroke = Stroke(width = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        when (icon) {
            AdviceIcon.SUIT -> {
                // 头盔 + 肩部轮廓
                drawCircle(color, radius = w * 0.16f, center = Offset(cx, h * 0.28f), style = stroke)
                val path = Path().apply {
                    moveTo(w * 0.24f, h * 0.80f)
                    quadraticTo(w * 0.26f, h * 0.52f, cx, h * 0.52f)
                    quadraticTo(w * 0.74f, h * 0.52f, w * 0.76f, h * 0.80f)
                }
                drawPath(path, color, style = stroke)
                drawLine(color, Offset(w * 0.36f, h * 0.80f), Offset(w * 0.64f, h * 0.80f), strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
            }
            AdviceIcon.SHIELD -> {
                val path = Path().apply {
                    moveTo(cx, h * 0.12f)
                    lineTo(w * 0.78f, h * 0.24f)
                    lineTo(w * 0.74f, h * 0.56f)
                    quadraticTo(w * 0.68f, h * 0.78f, cx, h * 0.90f)
                    quadraticTo(w * 0.32f, h * 0.78f, w * 0.26f, h * 0.56f)
                    lineTo(w * 0.22f, h * 0.24f)
                    close()
                }
                drawPath(path, color, style = stroke)
                drawLine(color, Offset(w * 0.38f, h * 0.50f), Offset(w * 0.48f, h * 0.62f), strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.48f, h * 0.62f), Offset(w * 0.64f, h * 0.38f), strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
            }
            AdviceIcon.SUN -> {
                drawCircle(color, radius = w * 0.17f, center = Offset(cx, cy), style = stroke)
                repeat(8) { i ->
                    val a = Math.toRadians((i * 45).toDouble())
                    val c = kotlin.math.cos(a).toFloat()
                    val s = kotlin.math.sin(a).toFloat()
                    drawLine(
                        color,
                        Offset(cx + c * w * 0.28f, cy + s * h * 0.28f),
                        Offset(cx + c * w * 0.39f, cy + s * h * 0.39f),
                        strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            AdviceIcon.THERMO -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.42f, h * 0.10f),
                    size = Size(w * 0.16f, h * 0.54f),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                    style = stroke,
                )
                drawCircle(color, radius = w * 0.14f, center = Offset(cx, h * 0.74f), style = stroke)
                drawLine(color, Offset(cx, h * 0.28f), Offset(cx, h * 0.64f), strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.62f, h * 0.22f), Offset(w * 0.70f, h * 0.22f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.62f, h * 0.36f), Offset(w * 0.68f, h * 0.36f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
            }
            AdviceIcon.WIND -> {
                listOf(0.34f, 0.50f, 0.66f).forEachIndexed { i, fy ->
                    val y = h * fy
                    val startX = w * (0.14f + i * 0.05f)
                    val endX = w * (0.70f + i * 0.06f)
                    drawLine(color, Offset(startX, y), Offset(endX, y), strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = color,
                        startAngle = 270f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(endX - w * 0.10f, y - h * 0.10f),
                        size = Size(w * 0.20f, h * 0.20f),
                        style = stroke,
                    )
                }
            }
            AdviceIcon.DUST -> {
                // 尘旋 + 颗粒
                val spiral = Path().apply {
                    moveTo(w * 0.20f, h * 0.56f)
                    cubicTo(w * 0.34f, h * 0.34f, w * 0.66f, h * 0.30f, w * 0.80f, h * 0.48f)
                    cubicTo(w * 0.90f, h * 0.62f, w * 0.66f, h * 0.72f, w * 0.48f, h * 0.64f)
                    cubicTo(w * 0.36f, h * 0.58f, w * 0.46f, h * 0.44f, w * 0.60f, h * 0.50f)
                }
                drawPath(spiral, color, style = stroke)
                drawCircle(color, radius = XinghouTokens.GlyphStroke.toPx(), center = Offset(w * 0.24f, h * 0.78f))
                drawCircle(color, radius = XinghouTokens.GlyphStrokeThin.toPx(), center = Offset(w * 0.78f, h * 0.78f))
                drawCircle(color, radius = XinghouTokens.GlyphStrokeThin.toPx(), center = Offset(w * 0.36f, h * 0.22f))
            }
            AdviceIcon.PRESSURE -> {
                drawArc(
                    color = color,
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(w * 0.14f, h * 0.22f),
                    size = Size(w * 0.72f, h * 0.72f),
                    style = stroke,
                )
                drawLine(color, Offset(cx, h * 0.68f), Offset(w * 0.66f, h * 0.40f), strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
                drawCircle(color, radius = XinghouTokens.GlyphStrokeBold.toPx(), center = Offset(cx, h * 0.68f))
                drawLine(color, Offset(w * 0.24f, h * 0.82f), Offset(w * 0.76f, h * 0.82f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
            }
            AdviceIcon.WATER -> {
                val drop = Path().apply {
                    moveTo(cx, h * 0.12f)
                    cubicTo(w * 0.72f, h * 0.42f, w * 0.76f, h * 0.58f, w * 0.68f, h * 0.72f)
                    cubicTo(w * 0.60f, h * 0.88f, w * 0.40f, h * 0.88f, w * 0.32f, h * 0.72f)
                    cubicTo(w * 0.24f, h * 0.58f, w * 0.28f, h * 0.42f, cx, h * 0.12f)
                    close()
                }
                drawPath(drop, color, style = stroke)
                drawArc(
                    color = color.copy(alpha = 0.55f),
                    startAngle = 120f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = Offset(w * 0.38f, h * 0.52f),
                    size = Size(w * 0.22f, h * 0.22f),
                    style = Stroke(width = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round),
                )
            }
            AdviceIcon.PULSE -> {
                val path = Path().apply {
                    moveTo(w * 0.10f, h * 0.54f)
                    lineTo(w * 0.32f, h * 0.54f)
                    lineTo(w * 0.42f, h * 0.30f)
                    lineTo(w * 0.56f, h * 0.74f)
                    lineTo(w * 0.66f, h * 0.50f)
                    lineTo(w * 0.90f, h * 0.50f)
                }
                drawPath(path, color, style = stroke)
            }
            AdviceIcon.SLEEP -> {
                drawArc(
                    color = color,
                    startAngle = 65f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(w * 0.18f, h * 0.16f),
                    size = Size(w * 0.64f, h * 0.68f),
                    style = Stroke(width = w * 0.13f, cap = StrokeCap.Round),
                )
                drawLine(color, Offset(w * 0.70f, h * 0.26f), Offset(w * 0.84f, h * 0.26f), strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
                drawLine(color, Offset(w * 0.78f, h * 0.34f), Offset(w * 0.88f, h * 0.34f), strokeWidth = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round)
            }
            AdviceIcon.SIGNAL -> {
                drawLine(color, Offset(cx, h * 0.86f), Offset(cx, h * 0.46f), strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round)
                drawCircle(color, radius = XinghouTokens.GlyphStrokeHeavy.toPx(), center = Offset(cx, h * 0.44f))
                drawArc(
                    color = color,
                    startAngle = 205f,
                    sweepAngle = 130f,
                    useCenter = false,
                    topLeft = Offset(w * 0.22f, h * 0.18f),
                    size = Size(w * 0.56f, h * 0.56f),
                    style = stroke,
                )
                drawArc(
                    color = color,
                    startAngle = 220f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(w * 0.34f, h * 0.30f),
                    size = Size(w * 0.32f, h * 0.32f),
                    style = Stroke(width = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round),
                )
            }
            AdviceIcon.OBSERVE -> {
                val path = Path().apply {
                    moveTo(w * 0.10f, cy)
                    quadraticTo(cx, h * 0.18f, w * 0.90f, cy)
                    quadraticTo(cx, h * 0.82f, w * 0.10f, cy)
                }
                drawPath(path, color, style = stroke)
                drawCircle(color, radius = w * 0.13f, center = Offset(cx, cy), style = stroke)
            }
            AdviceIcon.EQUIPMENT -> {
                // 六边形螺母
                val r = w * 0.34f
                val path = Path()
                repeat(6) { i ->
                    val a = Math.toRadians((60.0 * i - 30.0))
                    val px = cx + kotlin.math.cos(a).toFloat() * r
                    val py = cy + kotlin.math.sin(a).toFloat() * r
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path, color, style = stroke)
                drawCircle(color, radius = w * 0.13f, center = Offset(cx, cy), style = stroke)
            }
            AdviceIcon.STORM -> {
                val bolt = Path().apply {
                    moveTo(w * 0.56f, h * 0.10f)
                    lineTo(w * 0.30f, h * 0.54f)
                    lineTo(w * 0.50f, h * 0.54f)
                    lineTo(w * 0.42f, h * 0.90f)
                    lineTo(w * 0.72f, h * 0.44f)
                    lineTo(w * 0.52f, h * 0.44f)
                    close()
                }
                drawPath(bolt, color, style = stroke)
            }
        }
    }
}
