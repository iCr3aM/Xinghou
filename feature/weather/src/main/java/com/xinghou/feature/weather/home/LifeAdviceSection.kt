package com.xinghou.feature.weather.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.AdviceGlyph
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.LifeAdvice

/** 生活建议：无卡片、无内嵌瓦片，图标 + 标签直接落在画布上。 */
@Composable
internal fun LifeAdviceSection(
    body: CelestialBody,
    onAdviceClick: (LifeAdvice) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 540.dp) ComponentTokens.Advice.columnsWide else ComponentTokens.Advice.columns
        val gap = ComponentTokens.Advice.tileGap
        val cellWidth = (maxWidth - gap * (columns - 1)) / columns
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            body.advice.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    rowItems.forEach { advice ->
                        AdviceTile(
                            advice = advice,
                            cellWidth = cellWidth,
                            modifier = Modifier.weight(1f),
                            onClick = { onAdviceClick(advice) },
                        )
                    }
                    repeat(columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun AdviceTile(
    advice: LifeAdvice,
    cellWidth: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val labelSp = autoFitSp(
        advice.label,
        (cellWidth - 8.dp).coerceAtLeast(40.dp),
        XinghouTypeScale.Condition.fontSize.value,
        9f,
    )
    Column(
        modifier = modifier
            .heightIn(min = ComponentTokens.Advice.tileHeight)
            .xinghouClickable(
                onClick = onClick,
                pressedScale = 0.95f,
                contentDescription = "${advice.label}，点击查看建议",
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AdviceGlyph(icon = advice.icon, modifier = Modifier.size(ComponentTokens.Advice.iconSize), color = colors.inkSecondary)
        Spacer(Modifier.height(8.dp))
        Text(
            text = advice.label,
            color = colors.inkPrimary,
            fontSize = labelSp.sp,
            lineHeight = (labelSp * 1.25f).sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}
