package com.xinghou.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors

/**
 * 观测台编辑式区块头：2–4 字 Kicker 左对齐，可选右侧单行动作（48dp 热区）与说明。
 * 不使用编号、装饰图标或卡片容器。
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    caption: String? = null,
) {
    val colors = LocalXinghouColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LayoutTokens.sectionLabelHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            XinghouText(
                text = title,
                role = AdaptiveTextTokens.Kicker,
                color = colors.inkSecondary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (action != null) {
                Spacer(Modifier.width(LayoutTokens.rowGap))
                Box(
                    modifier = Modifier.heightIn(min = LayoutTokens.touchTargetMin),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    action()
                }
            }
        }
        if (!caption.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            XinghouText(
                text = caption,
                role = AdaptiveTextTokens.Caption,
                color = colors.inkSecondary,
                maxLines = 2,
            )
        }
    }
}
