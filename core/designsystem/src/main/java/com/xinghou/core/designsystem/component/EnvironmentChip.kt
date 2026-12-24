package com.xinghou.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale

/** 环境胶囊：图标 + 文案，可承载能见度 / 辐射 / 风速 / 空气等口径。 */
@Composable
fun EnvironmentChip(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val colors = LocalXinghouColors.current
    val clickModifier = if (onClick != null) Modifier.xinghouClickable(onClick = onClick) else Modifier
    Row(
        modifier = modifier
            .then(clickModifier)
            .clip(ShapeTokens.Full)
            .background(colors.plateRaised)
            .border(1.dp, colors.hairlineStrong, ShapeTokens.Full)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
        }
        Text(
            text = text,
            style = XinghouTypeScale.Caption,
            color = colors.inkPrimary,
            maxLines = 1,
        )
    }
}
