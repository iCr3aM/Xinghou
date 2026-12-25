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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.AdviceGlyph
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.rememberGlyphPhaseSource
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.LifeAdvice

/** 生活建议：无卡片、无内嵌瓦片，图标 + 标签直接落在画布上。 */
@Composable
internal fun LifeAdviceSection(
    body: CelestialBody,
    onAdviceClick: (LifeAdvice) -> Unit,
    modifier: Modifier = Modifier,
) {
    val advicePhase = rememberGlyphPhaseSource(
        MotionTokens.IconLoop.advicePeriodMs,
        enabled = LocalMotionEnabled.current,
    )
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 540.dp) ComponentTokens.Advice.columnsWide else ComponentTokens.Advice.columns
        val gap = ComponentTokens.Advice.tileGap
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            body.advice.chunked(columns).forEachIndexed { rowIndex, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    rowItems.forEachIndexed { columnIndex, advice ->
                        AdviceTile(
                            advice = advice,
                            index = rowIndex * columns + columnIndex,
                            phase = advicePhase,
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
    index: Int,
    onClick: () -> Unit,
    phase: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    Column(
        modifier = modifier
            .heightIn(min = ComponentTokens.Advice.tileHeight)
            .testTag("advice_tile_$index")
            .xinghouClickable(
                onClick = onClick,
                pressedScale = 0.95f,
                contentDescription = "${advice.label}，点击查看建议",
            )
            .padding(horizontal = 4.dp, vertical = LayoutTokens.rowGap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AdviceGlyph(
            icon = advice.icon,
            modifier = Modifier.size(ComponentTokens.Advice.iconSize),
            color = colors.inkSecondary,
            phase = phase,
        )
        Spacer(Modifier.height(LayoutTokens.rowGap))
        XinghouText(
            text = advice.label,
            role = AdaptiveTextTokens.Condition,
            color = colors.inkPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().testTag("advice_label_$index"),
            maxLines = 3,
        )
    }
}
