package com.xinghou.feature.weather.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.AdviceGlyph
import com.xinghou.core.designsystem.component.Plate
import com.xinghou.core.designsystem.component.PlateInset
import com.xinghou.core.designsystem.component.SectionHeader
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.LifeAdvice

@Composable
internal fun LifeAdviceSection(
    body: CelestialBody,
    onAdviceClick: (LifeAdvice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840
    val columns = if (wide) ComponentTokens.Advice.columnsWide else ComponentTokens.Advice.columns
    Plate(modifier = modifier) {
        SectionHeader(index = 4, title = "生活建议")
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.Advice.tileGap)) {
            body.advice.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ComponentTokens.Advice.tileGap),
                ) {
                    rowItems.forEach { advice ->
                        AdviceTile(
                            advice = advice,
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val labelSp = autoFitSp(advice.label, 70.dp, XinghouTypeScale.Condition.fontSize.value, 9f)
    PlateInset(
        modifier = modifier
            .heightIn(min = ComponentTokens.Advice.tileHeight)
            .xinghouClickable(
                onClick = onClick,
                pressedScale = 0.95f,
                contentDescription = "${advice.label}，点击查看建议",
            ),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 10.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AdviceGlyph(icon = advice.icon, modifier = Modifier.size(ComponentTokens.Advice.iconSize))
            Spacer(Modifier.height(6.dp))
            Text(
                text = advice.label,
                color = colors.inkPrimary,
                fontSize = labelSp.sp,
                lineHeight = (labelSp * 1.25f).sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
