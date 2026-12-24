package com.xinghou.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale

/** 编号式小节标题（01 / 02 / …），统一卡片头部节奏。 */
@Composable
fun SectionHeader(
    index: Int,
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LocalXinghouColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Text(
            text = index.toString().padStart(2, '0'),
            style = XinghouTypeScale.Kicker,
            color = colors.accentFunctional,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = XinghouTypeScale.Kicker,
            color = colors.inkSecondary,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) trailing()
    }
}
