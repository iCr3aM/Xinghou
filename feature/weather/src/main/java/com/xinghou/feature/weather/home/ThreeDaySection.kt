package com.xinghou.feature.weather.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.Plate
import com.xinghou.core.designsystem.component.SectionHeader
import com.xinghou.core.designsystem.component.TempRangeBar
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit

@Composable
internal fun ThreeDaySection(
    body: CelestialBody,
    unit: TemperatureUnit,
    onOpen15Day: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val compact = LocalConfiguration.current.screenWidthDp < 360
    val labelWidth = if (compact) ComponentTokens.ThreeDay.labelWidthCompact else ComponentTokens.ThreeDay.labelWidth
    val conditionWidth = if (compact) ComponentTokens.ThreeDay.conditionWidthCompact else ComponentTokens.ThreeDay.conditionWidth
    val tempWidth = if (compact) ComponentTokens.ThreeDay.tempWidthCompact else ComponentTokens.ThreeDay.tempWidth
    val glyphSize = if (compact) ComponentTokens.ThreeDay.glyphSizeCompact else ComponentTokens.ThreeDay.glyphSize
    val days = body.forecast.take(3)
    val globalLow = days.minOfOrNull { it.lowK ?: it.lowC.toDouble() } ?: 0.0
    val globalHigh = days.maxOfOrNull { it.highK ?: it.highC.toDouble() } ?: 1.0
    val span = (globalHigh - globalLow).coerceAtLeast(0.0001)

    Plate(modifier = modifier, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)) {
        SectionHeader(index = 1, title = "3 日预报")
        Spacer(Modifier.height(10.dp))
        days.forEachIndexed { index, day ->
            ThreeDayRow(
                day = day,
                unit = unit,
                labelWidth = labelWidth,
                conditionWidth = conditionWidth,
                tempWidth = tempWidth,
                glyphSize = glyphSize,
                rangeStart = (((day.lowK ?: day.lowC.toDouble()) - globalLow) / span).toFloat().coerceIn(0f, 1f),
                rangeEnd = (((day.highK ?: day.highC.toDouble()) - globalLow) / span).toFloat().coerceIn(0f, 1f),
            )
            if (index != days.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .height(1.dp)
                        .background(colors.divider),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ComponentTokens.ThreeDay.buttonHeight)
                .xinghouClickable(onClick = onOpen15Day, contentDescription = "查看 15 日天气")
                .background(colors.plateRaised, com.xinghou.core.designsystem.theme.tokens.ShapeTokens.PlateInset),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "查看 15 日天气",
                color = colors.inkPrimary,
                style = XinghouTypeScale.Button,
            )
        }
    }
}

@Composable
private fun ThreeDayRow(
    day: ForecastDay,
    unit: TemperatureUnit,
    labelWidth: androidx.compose.ui.unit.Dp,
    conditionWidth: androidx.compose.ui.unit.Dp,
    tempWidth: androidx.compose.ui.unit.Dp,
    glyphSize: androidx.compose.ui.unit.Dp,
    rangeStart: Float,
    rangeEnd: Float,
) {
    val colors = LocalXinghouColors.current
    val lowText = TemperatureFormatter.formatDayLow(day, unit)
    val highText = TemperatureFormatter.formatDayHigh(day, unit)
    val labelSp = autoFitSp(day.label, labelWidth, XinghouTypeScale.CardTitle.fontSize.value, 9f)
    val conditionSp = autoFitSp(day.condition, conditionWidth, XinghouTypeScale.Condition.fontSize.value, 8f)
    val tempSp = minOf(
        autoFitSp(lowText, tempWidth, XinghouTypeScale.NumericS.fontSize.value, 8f),
        autoFitSp(highText, tempWidth, XinghouTypeScale.NumericS.fontSize.value, 8f),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ComponentTokens.ThreeDay.rowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(modifier = Modifier.width(labelWidth), contentAlignment = Alignment.CenterStart) {
            Text(
                text = day.label,
                color = colors.inkPrimary,
                fontSize = labelSp.sp,
                lineHeight = (labelSp * 1.25f).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        Box(modifier = Modifier.width(conditionWidth), contentAlignment = Alignment.Center) {
            Text(
                text = day.condition,
                color = colors.inkSecondary,
                fontSize = conditionSp.sp,
                lineHeight = (conditionSp * 1.25f).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        WeatherGlyph(kind = day.glyph, modifier = Modifier.size(glyphSize))
        Box(modifier = Modifier.width(tempWidth), contentAlignment = Alignment.CenterEnd) {
            Text(
                text = lowText,
                color = colors.inkPrimary,
                fontSize = tempSp.sp,
                lineHeight = (tempSp * 1.25f).sp,
                maxLines = 1,
                textAlign = TextAlign.End,
            )
        }
        val fraction = ((rangeStart + rangeEnd) / 2f).coerceIn(0.1f, 0.9f)
        TempRangeBar(
            fraction = fraction,
            modifier = Modifier.weight(1f),
            accentStart = colors.dataRangeCold,
            accentMid = colors.accent,
            accentEnd = colors.dataRangeHot,
            height = ComponentTokens.ThreeDay.rangeBarHeight,
        )
        Box(modifier = Modifier.width(tempWidth), contentAlignment = Alignment.CenterEnd) {
            Text(
                text = highText,
                color = colors.inkPrimary,
                fontSize = tempSp.sp,
                lineHeight = (tempSp * 1.25f).sp,
                maxLines = 1,
                textAlign = TextAlign.End,
            )
        }
    }
}
