package com.xinghou.core.domain.env

import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureUnit
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

data class EnvironmentGroup(val title: String, val rows: List<Pair<String, String>>)

/** 把天体的真实环境字段转成四组展示行；整组无数据时省略。 */
fun buildEnvironmentGroups(body: CelestialBody): List<EnvironmentGroup> {
    val groups = mutableListOf<EnvironmentGroup>()

    val currentC = body.temperatureC.toDouble()
    val temperatureRows = mutableListOf<Pair<String, String>>()
    temperatureRows += "当前温度（摄氏）" to EnvironmentConverter.formatConvertedTemperatureC(currentC, TemperatureUnit.CELSIUS)
    temperatureRows += "当前温度（华氏）" to EnvironmentConverter.formatConvertedTemperatureC(currentC, TemperatureUnit.FAHRENHEIT)
    temperatureRows += "当前温度（开尔文）" to EnvironmentConverter.formatConvertedTemperatureC(currentC, TemperatureUnit.KELVIN)
    val pressureHpa = body.metrics.pressureHpa
    if (pressureHpa != null) {
        temperatureRows += "当前气压" to "${formatValue(pressureHpa, 1)} hPa"
        temperatureRows += "气压换算" to listOf(
            "${formatValue(EnvironmentConverter.hpaToKpa(pressureHpa), 1)} kPa",
            "${formatValue(EnvironmentConverter.hpaToBar(pressureHpa), 2)} bar",
            "${formatValue(EnvironmentConverter.hpaToAtm(pressureHpa), 3)} atm",
        ).joinToString(" / ")
    }
    groups += EnvironmentGroup("温度与气压", temperatureRows)

    val gravity = body.surfaceGravityMps2
    if (gravity != null && gravity > 0.0) {
        groups += EnvironmentGroup(
            "重力与重量",
            listOf(
                "重力比" to "约 ${formatValue(EnvironmentConverter.gravityRatio(gravity), 2)} g",
                "本地重力加速度" to "${formatValue(gravity, 2)} m/s²",
            ),
        )
    }

    val solarDay = body.solarDayHours
    val sidereal = body.siderealRotationHours
    if (solarDay != null || sidereal != null) {
        val timeRows = mutableListOf<Pair<String, String>>()
        if (solarDay != null && solarDay > 0.0) {
            val tidalLocked = sidereal != null && kotlin.math.abs(solarDay - sidereal) < 0.01
            timeRows += "太阳日" to formatLocalDay(solarDay, tidalLocked)
            EnvironmentConverter.earthDayToLocalDays(1.0, solarDay)?.let { localDays ->
                timeRows += "1 地球日折合" to "${formatValue(localDays, 2)} 本地日"
            }
        }
        if (sidereal != null && sidereal > 0.0 && (solarDay == null || kotlin.math.abs(solarDay - sidereal) >= 0.01)) {
            timeRows += "自转周期" to formatLocalDay(sidereal, false)
        }
        if (timeRows.isNotEmpty()) groups += EnvironmentGroup("时间", timeRows)
    }

    val commMin = body.commDelayOneWaySecondsMin
    val commMax = body.commDelayOneWaySecondsMax
    if (commMin != null && commMax != null) {
        val oneWay = EnvironmentConverter.formatDurationRange(commMin, commMax)
        val roundTrip = EnvironmentConverter.formatDurationRange(
            EnvironmentConverter.commDelayRoundTripSeconds(commMin),
            EnvironmentConverter.commDelayRoundTripSeconds(commMax),
        )
        val commRows = buildList {
            if (oneWay != null) add("单程" to oneWay)
            if (roundTrip != null) add("往返" to roundTrip)
        }
        if (commRows.isNotEmpty()) groups += EnvironmentGroup("通信时延", commRows)
    }
    return groups
}

private fun formatLocalDay(hours: Double, tidalLocked: Boolean): String {
    val note = if (tidalLocked) "（与公转周期相同）" else ""
    return if (hours >= 48.0) {
        "约 ${formatValue(hours, 2)} 小时（约 ${formatValue(hours / 24.0, 2)} 地球日）$note"
    } else {
        val wholeHours = floor(hours).toInt()
        var minutes = ((hours - wholeHours) * 60.0).roundToInt()
        val adjustedHours = if (minutes >= 60) {
            minutes -= 60
            wholeHours + 1
        } else {
            wholeHours
        }
        "约 $adjustedHours 小时 $minutes 分$note"
    }
}

private fun formatValue(value: Double, decimals: Int): String {
    val raw = String.format(Locale.US, "%.${decimals}f", value)
    return if (raw.contains('.')) raw.trimEnd('0').trimEnd('.') else raw
}
