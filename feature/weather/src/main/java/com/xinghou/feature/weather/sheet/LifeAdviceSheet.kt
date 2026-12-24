package com.xinghou.feature.weather.sheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.AdviceGlyph
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.Plate
import com.xinghou.core.designsystem.component.PlateInset
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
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
    XinghouSheet(onDismissRequest = onDismiss, modifier = modifier, heightFraction = 0.82f) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ComponentTokens.Sheet.headerHeight)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.size(ComponentTokens.Sheet.closeTouch))
                Text(
                    text = "生活建议",
                    color = colors.inkPrimary,
                    style = XinghouTypeScale.SheetTitle,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .size(ComponentTokens.Sheet.closeTouch)
                        .xinghouClickable(onClick = dismiss, contentDescription = "关闭生活建议"),
                    contentAlignment = Alignment.Center,
                ) {
                    ObservatoryGlyph(ObservatoryIcon.CLOSE, Modifier.size(20.dp), color = colors.inkPrimary)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 16.dp),
            ) {
                val headerText = "${body.condition}  ${TemperatureFormatter.formatBodyHigh(body, unit)} / ${TemperatureFormatter.formatBodyLow(body, unit)}"
                Text(
                    text = headerText,
                    color = colors.inkSecondary,
                    style = XinghouTypeScale.Condition,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = advice.label,
                    color = colors.inkPrimary,
                    style = XinghouTypeScale.PageTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (advice.reason.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = TemperatureFormatter.formatAdviceText(advice.reason, unit),
                        color = colors.inkSecondary,
                        style = XinghouTypeScale.Body,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (advice.detail.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = TemperatureFormatter.formatAdviceText(advice.detail, unit),
                        color = colors.inkSecondary,
                        style = XinghouTypeScale.Condition,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Plate(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    days.forEachIndexed { index, day ->
                        DayAdviceCard(
                            day = day,
                            advice = advice,
                            unit = unit,
                            special = body.extremeTemperatureK != null,
                            index = index,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (onOpenSettings != null) {
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .xinghouClickable(onClick = { dismiss(); onOpenSettings?.invoke() }, contentDescription = "数据说明与设置"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "数据说明", color = colors.inkTertiary, style = XinghouTypeScale.Caption)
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
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val tempText = "${TemperatureFormatter.formatDayHigh(day, unit)} / ${TemperatureFormatter.formatDayLow(day, unit)}"
    val adviceText = dayAdviceLabel(day, advice, index, special)
    val widthDp = 96.dp
    val labelSp = autoFitSp(day.label, widthDp, 15f, 9f)
    val tempSp = autoFitSp(tempText, widthDp, 12f, 7f)
    val adviceSp = autoFitSp(adviceText, widthDp, 13f, 8f)
    PlateInset(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(day.label, color = colors.inkPrimary, fontSize = labelSp.sp, lineHeight = (labelSp * 1.2f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(day.dateText, color = colors.inkSecondary, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(tempText, color = colors.inkSecondary, fontSize = tempSp.sp, lineHeight = (tempSp * 1.25f).sp, textAlign = TextAlign.Center, maxLines = 1)
            Spacer(Modifier.height(10.dp))
            AdviceGlyph(icon = advice.icon, modifier = Modifier.size(ComponentTokens.Advice.iconSize))
            Spacer(Modifier.height(8.dp))
            Text(adviceText, color = colors.inkPrimary, fontSize = adviceSp.sp, lineHeight = (adviceSp * 1.25f).sp, textAlign = TextAlign.Center, maxLines = 1)
        }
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
