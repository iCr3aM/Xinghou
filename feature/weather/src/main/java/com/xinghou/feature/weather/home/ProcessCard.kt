package com.xinghou.feature.weather.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.domain.climate.ProcessSummary

/** 过程摘要：区块标题由首页 SectionHeader 统一提供，内容仅保留主信息与说明。 */
@Composable
internal fun ProcessCard(summary: ProcessSummary, modifier: Modifier = Modifier) {
    val colors = LocalXinghouColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(text = summary.headline, color = colors.inkPrimary, style = XinghouTypeScale.SheetTitle)
        Spacer(Modifier.height(LayoutTokens.rowGap))
        Text(
            text = summary.caption,
            color = colors.inkSecondary,
            style = XinghouTypeScale.Caption,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
