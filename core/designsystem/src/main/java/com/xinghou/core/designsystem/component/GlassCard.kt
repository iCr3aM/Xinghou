package com.xinghou.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.XinghouTokens

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(XinghouTokens.Space20),
    tint: Color = XinghouTokens.CardTint,
    stroke: Color = XinghouTokens.CardStroke,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(XinghouTokens.CardCorner)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.28f))
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        tint.copy(alpha = (tint.alpha * 1.35f).coerceAtMost(0.22f)),
                        tint,
                        tint.copy(alpha = (tint.alpha * 0.72f)),
                    ),
                ),
            )
            .border(XinghouTokens.Space1, stroke, shape)
            .padding(contentPadding),
        content = content,
    )
}