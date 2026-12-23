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
import androidx.compose.ui.graphics.Color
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(XinghouTokens.CardCorner))
            .background(tint)
            .border(XinghouTokens.Space1, stroke, RoundedCornerShape(XinghouTokens.CardCorner))
            .padding(contentPadding),
        content = content,
    )
}