package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.XinghouTokens

private enum class DockIcon { LIST, LOCATE, PLUS }

@Composable
fun FloatingDock(
    onLocationsClick: () -> Unit,
    onNowClick: () -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockCircle(icon = DockIcon.LIST, label = "地点与星球", onClick = onLocationsClick)
        Box(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.12f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
                .clickable(onClick = onNowClick)
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(18.dp)) {
                val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val c = Offset(size.width / 2, size.height / 2)
                drawCircle(XinghouTokens.TextPrimary, radius = size.minDimension * 0.36f, center = c, style = stroke)
                drawLine(
                    XinghouTokens.TextPrimary,
                    Offset(size.width * 0.5f, size.height * 0.02f),
                    Offset(size.width * 0.5f, size.height * 0.30f),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(XinghouTokens.TextPrimary, radius = 2.dp.toPx(), center = c)
            }
        }
        DockCircle(icon = DockIcon.PLUS, label = "添加地点", onClick = onAddClick)
    }
}

@Composable
private fun DockCircle(
    icon: DockIcon,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (icon) {
                DockIcon.LIST -> {
                    listOf(0.28f, 0.5f, 0.72f).forEach { y ->
                        drawLine(
                            XinghouTokens.TextPrimary,
                            Offset(size.width * 0.16f, size.height * y),
                            Offset(size.width * 0.84f, size.height * y),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
                DockIcon.LOCATE -> {
                    val path = Path().apply {
                        moveTo(size.width * 0.5f, size.height * 0.16f)
                        lineTo(size.width * 0.5f, size.height * 0.84f)
                        moveTo(size.width * 0.16f, size.height * 0.5f)
                        lineTo(size.width * 0.84f, size.height * 0.5f)
                    }
                    drawPath(path, XinghouTokens.TextPrimary, style = stroke)
                }
                DockIcon.PLUS -> {
                    val path = Path().apply {
                        moveTo(size.width * 0.5f, size.height * 0.18f)
                        lineTo(size.width * 0.5f, size.height * 0.82f)
                        moveTo(size.width * 0.18f, size.height * 0.5f)
                        lineTo(size.width * 0.82f, size.height * 0.5f)
                    }
                    drawPath(path, XinghouTokens.TextPrimary, style = stroke)
                }
            }
        }
    }
}
