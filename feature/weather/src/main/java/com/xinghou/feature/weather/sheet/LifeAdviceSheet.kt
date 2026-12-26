package com.xinghou.feature.weather.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.AdviceGlyph
import com.xinghou.core.designsystem.component.Hairline
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.rememberGlyphPhaseSource
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.domain.advice.dailyAdviceFor
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit

@Composable
fun LifeAdviceSheet(
    body: CelestialBody,
    advice: LifeAdvice,
    unit: TemperatureUnit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val days = body.forecast.take(3)
    val advicePhase = rememberGlyphPhaseSource(
        MotionTokens.IconLoop.advicePeriodMs,
        enabled = LocalMotionEnabled.current,
    )
    XinghouSheet(onDismissRequest = onDismiss, modifier = modifier, heightFraction = 0.70f) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            XinghouSheetHeader(
                title = "生活建议",
                onClose = dismiss,
                closeDescription = "关闭生活建议",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LayoutTokens.pageHorizontalPadding),
            ) {
                Text(
                    text = advice.label,
                    color = colors.inkPrimary,
                    style = XinghouTypeScale.PageTitle,
                )
                if (advice.reason.isNotBlank()) {
                    Spacer(Modifier.height(LayoutTokens.rowGap))
                    Text(
                        text = TemperatureFormatter.formatAdviceText(advice.reason, unit),
                        color = colors.inkSecondary,
                        style = XinghouTypeScale.Body,
                    )
                }
                if (advice.detail.isNotBlank()) {
                    Spacer(Modifier.height(LayoutTokens.rowGap))
                    Text(
                        text = TemperatureFormatter.formatAdviceText(advice.detail, unit),
                        color = colors.inkSecondary,
                        style = XinghouTypeScale.Condition,
                    )
                }
            }
            Spacer(Modifier.height(LayoutTokens.cardInnerPadding))
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = LayoutTokens.pageHorizontalPadding)) {
                Hairline(color = colors.hairlineStrong)
                Spacer(Modifier.height(LayoutTokens.itemGap))
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(LayoutTokens.itemGap),
                    ) {
                        days.forEachIndexed { index, day ->
                            if (index > 0) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .fillMaxHeight()
                                        .background(colors.divider),
                                )
                            }
                            DayAdviceCard(
                                day = day,
                                index = index,
                                advice = advice,
                                unit = unit,
                                special = body.extremeTemperatureK != null,
                                phase = advicePhase,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(LayoutTokens.itemGap))
                Hairline(color = colors.divider)
            }
        }
    }
}

@Composable
private fun DayAdviceCard(
    day: ForecastDay,
    index: Int,
    advice: LifeAdvice,
    unit: TemperatureUnit,
    special: Boolean,
    phase: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val density = LocalDensity.current
    val largeText = with(density) {
        AdaptiveTextTokens.RowLabel.base.lineHeight.toDp().value / AdaptiveTextTokens.RowLabel.base.lineHeight.value
    } >= 1.5f
    val highText = TemperatureFormatter.formatDayHigh(day, unit)
    val lowText = TemperatureFormatter.formatDayLow(day, unit)
    val tempText = if (largeText) "高 $highText\n低 $lowText" else "$highText / $lowText"
    val daily = dailyAdviceFor(day, advice, unit, special, dayIndex = index)
    Column(
        modifier = modifier
            .testTag("life_day_col_$index")
            .padding(horizontal = 4.dp, vertical = LayoutTokens.rowGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        XinghouText(
            text = day.label,
            role = AdaptiveTextTokens.ItemTitle,
            color = colors.inkPrimary,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().testTag("life_day_label_$index"),
            maxLines = 2,
        )
        Spacer(Modifier.height(LayoutTokens.rowGap))
        XinghouText(
            text = day.dateText,
            role = AdaptiveTextTokens.Micro,
            color = colors.inkSecondary,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
            maxLines = 1,
        )
        Spacer(Modifier.height(LayoutTokens.rowGap))
        XinghouText(
            text = tempText,
            role = AdaptiveTextTokens.Caption,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
            maxLines = 4,
        )
        Spacer(Modifier.height(LayoutTokens.rowGap))
        AdviceGlyph(
            icon = daily.icon,
            modifier = Modifier.size(ComponentTokens.Advice.iconSize),
            color = colors.inkSecondary,
            phase = phase,
        )
        Spacer(Modifier.height(LayoutTokens.rowGap))
        XinghouText(
            text = daily.label,
            role = AdaptiveTextTokens.Condition,
            color = colors.inkPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2,
            lineBreak = LineBreak.Paragraph,
        )
        Spacer(Modifier.height(LayoutTokens.rowGap))
        XinghouText(
            text = daily.summary,
            role = AdaptiveTextTokens.Caption,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().testTag("life_day_summary_$index"),
            maxLines = Int.MAX_VALUE,
            lineBreak = LineBreak.Paragraph,
        )
    }
}
