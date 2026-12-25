package com.xinghou.feature.weather.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale

@Composable
internal fun FooterNote(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalXinghouColors.current
    Box(
        modifier = modifier.testTag("footer_data_note")
            .fillMaxWidth()
            .heightIn(min = LayoutTokens.touchTargetMin)
            .xinghouClickable(
                onClick = onOpenSettings,
                pressedScale = 0.98f,
                contentDescription = "数据说明与设置",
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "数据说明",
            color = colors.inkTertiary,
            style = XinghouTypeScale.Caption,
        )
    }
}
