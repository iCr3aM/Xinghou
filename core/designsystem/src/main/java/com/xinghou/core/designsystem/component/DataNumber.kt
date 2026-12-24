package com.xinghou.core.designsystem.component

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale

/** 等宽数字 + 单位：基线对齐，不因数值变化跳动。 */
@Composable
fun DataNumber(
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    valueStyle: TextStyle = XinghouTypeScale.NumericS,
    unitStyle: TextStyle = XinghouTypeScale.Caption,
    valueColor: Color = LocalXinghouColors.current.inkPrimary,
    unitColor: Color = LocalXinghouColors.current.inkSecondary,
    maxLines: Int = 1,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            text = value,
            style = valueStyle,
            color = valueColor,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alignByBaseline(),
        )
        if (!unit.isNullOrBlank()) {
            Text(
                text = unit,
                style = unitStyle,
                color = unitColor,
                maxLines = 1,
                modifier = Modifier
                    .padding(start = 2.dp)
                    .alignByBaseline(),
            )
        }
    }
}
