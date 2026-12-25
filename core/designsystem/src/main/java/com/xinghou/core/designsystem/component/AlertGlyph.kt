package com.xinghou.core.designsystem.component

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind

/**
 * 预警与风险语义图标：圆形轻底章 + 类别极简符号 + 类型小标记。
 * 颜色只取预警四级安全色，不随目的地主题色变化。
 */
@Composable
fun AlertGlyph(
    kind: HazardKind,
    category: HazardCategory,
    severity: AlertSeverity,
    persistent: Boolean,
    modifier: Modifier = Modifier.size(22.dp),
) {
    val colors = LocalXinghouColors.current
    val severityColor = when (severity) {
        AlertSeverity.INFO -> colors.statusInfo
        AlertSeverity.NOTICE -> colors.statusNotice
        AlertSeverity.WARN -> colors.statusWarn
        AlertSeverity.SEVERE -> colors.statusSevere
    }
    GlyphCanvas(modifier = modifier) {
        drawCircle(severityColor.copy(alpha = 0.16f), radius = 10.5f, center = Offset(12f, 12f))
        drawCircle(
            color = severityColor.copy(alpha = 0.55f),
            radius = 10.5f,
            center = Offset(12f, 12f),
            style = Stroke(width = 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val stroke = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (category) {
            HazardCategory.THERMAL -> {
                drawRoundRect(
                    color = severityColor,
                    topLeft = Offset(10.9f, 6.4f),
                    size = Size(2.2f, 7.6f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.1f, 1.1f),
                    style = stroke,
                )
                drawCircle(severityColor, radius = 2.1f, center = Offset(12f, 16.2f), style = stroke)
            }
            HazardCategory.ATMOSPHERE -> {
                drawLine(severityColor, Offset(7.2f, 9.8f), Offset(16.8f, 9.8f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawLine(severityColor, Offset(8.2f, 12.4f), Offset(15.8f, 12.4f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                drawLine(severityColor, Offset(7.2f, 15f), Offset(16.8f, 15f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
            HazardCategory.WIND -> {
                listOf(9.4f, 12.2f, 15f).forEachIndexed { index, y ->
                    val startX = 6.8f + index * 0.8f
                    val endX = 15.2f + index * 0.9f
                    drawLine(severityColor, Offset(startX, y), Offset(endX, y), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                    drawArc(
                        color = severityColor,
                        startAngle = 270f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(endX - 1.7f, y - 1.7f),
                        size = Size(3.4f, 3.4f),
                        style = stroke,
                    )
                }
            }
            HazardCategory.RADIATION -> {
                drawCircle(severityColor, radius = 1.9f, center = Offset(12f, 12f))
                repeat(4) { index ->
                    val a = Math.toRadians((index * 90 + 45).toDouble())
                    val c = kotlin.math.cos(a).toFloat()
                    val s = kotlin.math.sin(a).toFloat()
                    drawLine(
                        color = severityColor,
                        start = Offset(12f + c * 4.4f, 12f + s * 4.4f),
                        end = Offset(12f + c * 6.4f, 12f + s * 6.4f),
                        strokeWidth = GlyphSpec.StrokePrimary,
                        cap = StrokeCap.Round,
                    )
                }
            }
            HazardCategory.ACTIVITY -> {
                val pulse = Path().apply {
                    moveTo(6.8f, 13f)
                    lineTo(9.6f, 13f)
                    lineTo(11f, 9f)
                    lineTo(13f, 15.6f)
                    lineTo(14.4f, 11.6f)
                    lineTo(17.2f, 11.6f)
                }
                drawPath(pulse, severityColor, style = stroke)
            }
            HazardCategory.ORBITAL -> {
                drawOval(
                    color = severityColor,
                    topLeft = Offset(5.8f, 8.8f),
                    size = Size(12.4f, 6.4f),
                    style = stroke,
                )
                drawCircle(severityColor, radius = 1.6f, center = Offset(16.4f, 10.4f))
            }
            HazardCategory.ENVIRONMENT -> {
                drawArc(
                    color = severityColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(6.4f, 8.6f),
                    size = Size(11.2f, 11.2f),
                    style = stroke,
                )
                drawLine(severityColor, Offset(5.6f, 15.4f), Offset(18.4f, 15.4f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            }
        }
        when (kind) {
            HazardKind.WARNING -> drawCircle(severityColor, radius = 1.4f, center = Offset(17.2f, 6.8f))
            HazardKind.RISK -> drawLine(severityColor, Offset(16.2f, 6.8f), Offset(18.2f, 6.8f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
            HazardKind.WATCH -> drawCircle(severityColor, radius = 1.4f, center = Offset(17.2f, 6.8f), style = Stroke(width = 1.2f))
        }
        if (persistent) {
            drawLine(severityColor, Offset(9.2f, 19.2f), Offset(14.8f, 19.2f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
        }
    }
}
