package com.xinghou.feature.weather.sheet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.AdviceGlyph
import com.xinghou.core.designsystem.component.Hairline
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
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
    onOpenSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val days = body.forecast.take(3)
    XinghouSheet(onDismissRequest = onDismiss, modifier = modifier, heightFraction = 0.70f) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = LayoutTokens.cardSpacing),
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
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = TemperatureFormatter.formatAdviceText(advice.reason, unit),
                        color = colors.inkSecondary,
                        style = XinghouTypeScale.Body,
                    )
                }
                if (advice.detail.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = TemperatureFormatter.formatAdviceText(advice.detail, unit),
                        color = colors.inkSecondary,
                        style = XinghouTypeScale.Condition,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = LayoutTokens.pageHorizontalPadding)) {
                Hairline(color = colors.hairlineStrong)
                Spacer(Modifier.height(12.dp))
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val cellWidth = ((maxWidth - LayoutTokens.itemGap * 4 - 2.dp) / 3).coerceAtLeast(48.dp)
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
                                advice = advice,
                                unit = unit,
                                special = body.extremeTemperatureK != null,
                                index = index,
                                widthDp = cellWidth,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Hairline(color = colors.divider)
            }
            if (onOpenSettings != null) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LayoutTokens.pageHorizontalPadding)
                        .height(LayoutTokens.touchTargetMin)
                        .xinghouClickable(onClick = { dismiss(); onOpenSettings?.invoke() }, contentDescription = "数据说明与设置"),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(text = "数据说明", color = colors.inkSecondary, style = XinghouTypeScale.Button)
                }
            }
        }
    }
}

@Composable
private fun DayAdviceCard(
    day: ForecastDay,
    advice: LifeAdvice,
    unit: TemperatureUnit,
    special: Boolean,
    index: Int,
    widthDp: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val tempText = "${TemperatureFormatter.formatDayHigh(day, unit)} / ${TemperatureFormatter.formatDayLow(day, unit)}"
    val adviceText = dayAdviceLabel(day, advice, index, special)
    val labelSp = autoFitSp(day.label, widthDp, 15f, 8f)
    val tempSp = minOf(
        autoFitSp(tempText, widthDp * 2f, 12f, 7f),
        XinghouTypeScale.Caption.fontSize.value,
    )
    val adviceSp = autoFitSp(adviceText, widthDp, 13f, 7f)
    Column(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(day.label, color = colors.inkPrimary, fontSize = labelSp.sp, lineHeight = (labelSp * 1.2f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(day.dateText, color = colors.inkSecondary, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(tempText, color = colors.inkSecondary, fontSize = tempSp.sp, lineHeight = (tempSp * 1.25f).sp, textAlign = TextAlign.Center, maxLines = 2)
        Spacer(Modifier.height(10.dp))
        AdviceGlyph(icon = advice.icon, modifier = Modifier.size(ComponentTokens.Advice.iconSize), color = colors.inkSecondary)
        Spacer(Modifier.height(8.dp))
        Text(adviceText, color = colors.inkPrimary, fontSize = adviceSp.sp, lineHeight = (adviceSp * 1.25f).sp, textAlign = TextAlign.Center, maxLines = 1)
    }
}

private fun dayAdviceLabel(day: ForecastDay, advice: LifeAdvice, index: Int, special: Boolean): String {
    val condition = day.condition
    val highC = day.highC
    val range = day.highC - day.lowC
    val labels = when {
        special -> listOf("防护出行", "观景窗口", "休整留意")
        condition.contains("雨") -> listOf("防雨出行", "防滑留意", "防雨出行")
        condition.contains("雪") -> listOf("防雪防滑", "防寒穿搭", "防雪防滑")
        highC <= -15 -> listOf("防寒穿搭", "保暖出行", "防寒穿搭")
        range >= 15 -> listOf("温差留意", "分层穿搭", "温差留意")
        highC >= 32 -> listOf("防晒补水", "遮阳出行", "补水休整")
        else -> listOf(advice.label, "轻装出行", "行程留意")
    }
    return labels[index % labels.size]
}
