package com.xinghou.core.domain.climate

import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DayActual
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo

/** 15 日竖向列表的视图行；今日始终落在第 2 行（索引 1，跟随昨日列）。 */
data class FifteenDayRow(
    val label: String,
    val dateText: String,
    val condition: String,
    val nightCondition: String,
    val glyph: WeatherGlyphKind,
    val nightGlyph: WeatherGlyphKind,
    val highText: String,
    val lowText: String,
    val highK: Double,
    val lowK: Double,
    val windLabel: String,
    val windDirectionDeg: Int?,
    val probability: Int?,
    val isToday: Boolean,
    val isYesterday: Boolean,
    val hasNightDifference: Boolean,
)

/** 构建昨日 + 15 日共 16 行；返回行列表与今日索引。 */
fun fifteenDayRows(body: CelestialBody, unit: TemperatureUnit): Pair<List<FifteenDayRow>, Int> {
    val todayIndex = if (body.yesterday != null) 1 else 0
    val views = buildList {
        body.yesterday?.let { add(it.toRow(unit)) }
        val forecastTodayIndex = if (body.yesterday != null) todayIndex - 1 else 0
        body.forecast15.forEachIndexed { index, day ->
            add(day.toRow(unit, isToday = index == forecastTodayIndex))
        }
    }
    return views to todayIndex
}

/** 夜间描述若以白天现象开头（如「晴 低温」），去掉与白天重复的前缀，只保留差异信息。 */
fun stripNightPrefix(dayCondition: String, nightCondition: String): String {
    if (nightCondition == dayCondition) return ""
    if (dayCondition.isNotBlank() && nightCondition.startsWith(dayCondition)) {
        return nightCondition.removePrefix(dayCondition).trim()
    }
    return nightCondition
}

private fun DayActual.toRow(unit: TemperatureUnit): FifteenDayRow {
    val wind = this.wind
    val night = stripNightPrefix(condition, nightCondition)
    return FifteenDayRow(
        label = "昨天",
        dateText = dateText,
        condition = condition,
        nightCondition = night,
        glyph = glyph,
        nightGlyph = nightGlyph,
        highText = highK?.let { TemperatureFormatter.formatKelvin(it, unit, compact = true) }
            ?: TemperatureFormatter.format(highC, unit),
        lowText = lowK?.let { TemperatureFormatter.formatKelvin(it, unit, compact = true) }
            ?: TemperatureFormatter.format(lowC, unit),
        highK = highK ?: (highC + 273.15),
        lowK = lowK ?: (lowC + 273.15),
        windLabel = wind?.shortText() ?: "—",
        windDirectionDeg = wind?.directionDeg,
        probability = null,
        isToday = false,
        isYesterday = true,
        hasNightDifference = night.isNotBlank() || nightGlyph != glyph,
    )
}

private fun ForecastDay.toRow(unit: TemperatureUnit, isToday: Boolean): FifteenDayRow {
    val parsedWind = wind ?: WindInfo.parse(windText)
    val night = stripNightPrefix(condition, nightCondition)
    return FifteenDayRow(
        label = label,
        dateText = dateText,
        condition = condition,
        nightCondition = night,
        glyph = glyph,
        nightGlyph = nightGlyph,
        highText = TemperatureFormatter.formatDayHigh(this, unit),
        lowText = TemperatureFormatter.formatDayLow(this, unit),
        highK = highK ?: (highC + 273.15),
        lowK = lowK ?: (lowC + 273.15),
        windLabel = parsedWind?.shortText() ?: windText?.take(12).orEmpty(),
        windDirectionDeg = parsedWind?.directionDeg,
        probability = probability,
        isToday = isToday,
        isYesterday = false,
        hasNightDifference = night.isNotBlank() || nightGlyph != glyph,
    )
}
