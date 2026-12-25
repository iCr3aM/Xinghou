package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors

/**
 * 温度区间轨：底色轨 + 从 startFraction 到 endFraction 的温度区间渐变段。
 * 区间由当日最低/最高在 3 日或 15 日全局区间中的归一比例决定。
 */
@Composable
fun TempRangeBar(
    startFraction: Float,
    endFraction: Float,
    modifier: Modifier = Modifier,
    accentStart: Color = LocalXinghouColors.current.dataRangeCold,
    accentMid: Color = LocalXinghouColors.current.accent,
    accentEnd: Color = LocalXinghouColors.current.dataRangeHot,
    height: Dp = 4.dp,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier) {
        val h = size.height
        val radius = CornerRadius(h * 0.5f)
        val trackH = minOf(h, height.toPx())
        val top = (h - trackH) * 0.5f
        drawRoundRect(
            color = colors.dataRangeTrack,
            topLeft = Offset(0f, top),
            size = Size(size.width, trackH),
            cornerRadius = CornerRadius(trackH * 0.5f),
        )
        val start = startFraction.coerceIn(0f, 1f)
        val end = endFraction.coerceIn(start, 1f)
        val left = size.width * start
        val right = size.width * end
        val width = (right - left).coerceAtLeast(trackH)
        val drawLeft = left.coerceAtMost(size.width - width).coerceAtLeast(0f)
        drawRoundRect(
            brush = Brush.horizontalGradient(
                listOf(accentStart, accentMid, accentEnd),
                startX = drawLeft,
                endX = drawLeft + width,
            ),
            topLeft = Offset(drawLeft, top),
            size = Size(width, trackH),
            cornerRadius = CornerRadius(trackH * 0.5f),
        )
        val dotX = ((left + right) * 0.5f).coerceIn(trackH * 0.5f, size.width - trackH * 0.5f)
        drawCircle(colors.inkPrimary, radius = trackH * 0.62f, center = Offset(dotX, top + trackH * 0.5f))
    }
}
