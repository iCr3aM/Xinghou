package com.xinghou.feature.weather.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.Hairline
import com.xinghou.core.designsystem.component.TempRangeBar
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit

/** 三日预报：无卡片容器，标签 / 天气 / 温度一行，区间轨独占下一行，窄屏与大字体不截断。 */
@Composable
internal fun ThreeDaySection(
    body: CelestialBody,
    unit: TemperatureUnit,
    onOpen15Day: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val compact = LocalConfiguration.current.screenWidthDp < 360
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val labelWidth = if (compact) ComponentTokens.ThreeDay.labelWidthCompact else ComponentTokens.ThreeDay.labelWidth
    val tempWidth = if (compact) ComponentTokens.ThreeDay.tempWidthCompact else ComponentTokens.ThreeDay.tempWidth
    val glyphSize = if (compact) ComponentTokens.ThreeDay.glyphSizeCompact else ComponentTokens.ThreeDay.glyphSize
    val days = body.forecast.take(3)
    val globalLow = days.minOfOrNull { it.lowK ?: (it.lowC + 273.15) } ?: 0.0
    val globalHigh = days.maxOfOrNull { it.highK ?: (it.highC + 273.15) } ?: 1.0
    val span = (globalHigh - globalLow).coerceAtLeast(0.0001)

    Column(modifier = modifier.fillMaxWidth()) {
        days.forEachIndexed { index, day ->
            ThreeDayRow(
                day = day,
                unit = unit,
                labelWidth = labelWidth,
                tempWidth = tempWidth,
                glyphSize = glyphSize,
                rowMinHeight = (if (compact) ComponentTokens.ThreeDay.rowHeightCompact else ComponentTokens.ThreeDay.rowHeight) * fontScale.coerceAtMost(1.5f),
                rangeStart = (((day.lowK ?: (day.lowC + 273.15)) - globalLow) / span).toFloat().coerceIn(0f, 1f),
                rangeEnd = (((day.highK ?: (day.highC + 273.15)) - globalLow) / span).toFloat().coerceIn(0f, 1f),
            )
            if (index != days.lastIndex) {
                Hairline(modifier = Modifier.padding(vertical = 2.dp), color = colors.divider)
            }
        }
        Hairline(color = colors.divider)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LayoutTokens.touchTargetMin)
                .xinghouClickable(onClick = onOpen15Day, contentDescription = "查看 15 日天气预报"),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                text = "查看 15 日天气预报",
                color = colors.accentFunctional,
                style = XinghouTypeScale.Button,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ThreeDayRow(
    day: ForecastDay,
    unit: TemperatureUnit,
    labelWidth: androidx.compose.ui.unit.Dp,
    tempWidth: androidx.compose.ui.unit.Dp,
    glyphSize: androidx.compose.ui.unit.Dp,
    rowMinHeight: androidx.compose.ui.unit.Dp,
    rangeStart: Float,
    rangeEnd: Float,
) {
    val colors = LocalXinghouColors.current
    val lowText = TemperatureFormatter.formatDayLow(day, unit)
    val highText = TemperatureFormatter.formatDayHigh(day, unit)
    val labelSp = autoFitSp(day.label, labelWidth, XinghouTypeScale.CardTitle.fontSize.value, 8f)
    val tempSp = minOf(
        autoFitSp(lowText, tempWidth, XinghouTypeScale.NumericS.fontSize.value, 5.5f),
        autoFitSp(highText, tempWidth, XinghouTypeScale.NumericS.fontSize.value, 5.5f),
    )
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = rowMinHeight),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LayoutTokens.rowGap),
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
            WeatherGlyph(kind = day.glyph, modifier = Modifier.size(glyphSize))
            Text(
                text = day.condition,
                color = colors.inkSecondary,
                style = XinghouTypeScale.Condition,
                maxLines = 2,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = lowText,
                color = colors.inkSecondary,
                fontSize = tempSp.sp,
                lineHeight = (tempSp * 1.25f).sp,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(tempWidth),
            )
            Text(
                text = highText,
                color = colors.inkPrimary,
                fontSize = tempSp.sp,
                lineHeight = (tempSp * 1.25f).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.width(tempWidth),
            )
        }
        TempRangeBar(
            startFraction = rangeStart,
            endFraction = rangeEnd,
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp),
            accentStart = colors.dataRangeCold,
            accentMid = colors.accent,
            accentEnd = colors.dataRangeHot,
            height = ComponentTokens.ThreeDay.rangeBarHeight,
        )
        Spacer(Modifier.height(6.dp))
    }
}
