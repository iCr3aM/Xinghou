package com.xinghou.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.XinghouTokens

@Composable
fun TempRangeBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    accentStart: Color = XinghouTokens.AccentGreen,
    accentMid: Color = XinghouTokens.AccentYellow,
    accentEnd: Color = XinghouTokens.AccentOrange,
    height: Dp = XinghouTokens.Space6,
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0.08f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(accentStart, accentMid, accentEnd))),
        )
    }
}