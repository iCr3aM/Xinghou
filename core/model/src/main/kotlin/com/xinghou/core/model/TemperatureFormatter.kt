package com.xinghou.core.model

import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.TemperatureUnit
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.roundToLong

object TemperatureFormatter {
    private val superscripts = mapOf('0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹', '-' to '⁻')

    /** 统一使用数学负号 U+2212，避免与连字符混淆；正温度不带加号。 */
    fun formatCelsius(value: Int): String = format(value, TemperatureUnit.CELSIUS)

    fun format(valueC: Int, unit: TemperatureUnit = TemperatureUnit.CELSIUS): String {
        val shown = when (unit) {
            TemperatureUnit.CELSIUS -> valueC.toLong()
            TemperatureUnit.FAHRENHEIT -> (valueC * 9.0 / 5.0 + 32.0).roundToLong()
            TemperatureUnit.KELVIN -> (valueC + 273.15).roundToLong()
        }
        // 百万级以上的极端温度自动转科学计数，避免超长数字撑破版面。
        if (shown >= 1_000_000L || shown <= -1_000_000L) {
            return scientific(shown.toDouble(), compact = false) + unitSuffix(unit)
        }
        return grouped(shown) + unitSuffix(unit)
    }

    /** 特殊天体使用开尔文本征温度；按当前单位换算，极端值自动科学计数。 */
    fun formatKelvin(kelvin: Double, unit: TemperatureUnit = TemperatureUnit.CELSIUS, compact: Boolean = false): String {
        val shown = when (unit) {
            TemperatureUnit.KELVIN -> kelvin
            TemperatureUnit.CELSIUS -> kelvin - 273.15
            TemperatureUnit.FAHRENHEIT -> (kelvin - 273.15) * 9.0 / 5.0 + 32.0
        }
        val abs = abs(shown)
        val suffix = unitSuffix(unit)
        if (abs >= 100_000.0) {
            return scientific(shown, compact) + suffix
        }
        val rounded = shown.roundToLong()
        if (abs(shown - rounded) >= 0.05 && abs(shown) < 1000.0) {
            return String.format(java.util.Locale.US, "%.1f", shown).replace('-', '−') + suffix
        }
        return grouped(rounded) + suffix
    }

    /**
     * 极端本征温度（K 存储）与普通温度共用同一套单位换算：
     * °C/°F/K 切换后所有界面显示的单位随所选单位变化，不再回退 K。
     */
    fun formatBody(body: CelestialBody, unit: TemperatureUnit = TemperatureUnit.CELSIUS, compact: Boolean = false): String {
        val extreme = body.extremeTemperatureK
        if (extreme != null) return formatKelvin(extreme, unit, compact)
        return if (compact) formatCompact(body.temperatureC, unit) else format(body.temperatureC, unit)
    }

    fun formatBodyHigh(body: CelestialBody, unit: TemperatureUnit = TemperatureUnit.CELSIUS, compact: Boolean = false): String {
        val k = body.extremeHighK
        if (k != null) return formatKelvin(k, unit, compact)
        return if (compact) formatCompact(body.highC, unit) else format(body.highC, unit)
    }

    fun formatBodyLow(body: CelestialBody, unit: TemperatureUnit = TemperatureUnit.CELSIUS, compact: Boolean = false): String {
        val k = body.extremeLowK
        if (k != null) return formatKelvin(k, unit, compact)
        return if (compact) formatCompact(body.lowC, unit) else format(body.lowC, unit)
    }

    fun formatHourly(point: HourlyPoint, unit: TemperatureUnit = TemperatureUnit.CELSIUS): String {
        val k = point.temperatureK
        if (k != null) return formatKelvin(k, unit, compact = true)
        return formatCompact(point.temperatureC, unit)
    }

    fun formatDayLow(day: ForecastDay, unit: TemperatureUnit = TemperatureUnit.CELSIUS, compact: Boolean = true): String =
        formatDayLow(day.lowK, day.lowC, unit, compact)

    fun formatDayHigh(day: ForecastDay, unit: TemperatureUnit = TemperatureUnit.CELSIUS, compact: Boolean = true): String =
        formatDayHigh(day.highK, day.highC, unit, compact)

    fun formatDayLow(lowK: Double?, lowC: Int, unit: TemperatureUnit = TemperatureUnit.CELSIUS, compact: Boolean = true): String {
        if (lowK != null) return formatKelvin(lowK, unit, compact = compact)
        return if (compact) formatCompact(lowC, unit) else format(lowC, unit)
    }

    fun formatDayHigh(highK: Double?, highC: Int, unit: TemperatureUnit = TemperatureUnit.CELSIUS, compact: Boolean = true): String {
        if (highK != null) return formatKelvin(highK, unit, compact = compact)
        return if (compact) formatCompact(highC, unit) else format(highC, unit)
    }

    fun formatDayRange(day: ForecastDay, unit: TemperatureUnit = TemperatureUnit.CELSIUS, compact: Boolean = true): String =
        "${formatDayHigh(day, unit, compact)} / ${formatDayLow(day, unit, compact)}"

    private val adviceToken = Regex("\\{\\{T:(-?\\d+)\\}\\}")

    fun formatAdviceText(text: String, unit: TemperatureUnit = TemperatureUnit.CELSIUS): String =
        adviceToken.replace(text) { m -> format(m.groupValues[1].toInt(), unit) }

    private fun unitSuffix(unit: TemperatureUnit): String = when (unit) {
        TemperatureUnit.CELSIUS -> "°"
        TemperatureUnit.FAHRENHEIT -> "°F"
        TemperatureUnit.KELVIN -> "K"
    }

    private fun scientific(value: Double, compact: Boolean): String {
        val sign = if (value < 0) "−" else ""
        val abs = abs(value)
        var exp = kotlin.math.floor(kotlin.math.log10(abs)).toInt()
        var mantissa = abs / Math.pow(10.0, exp.toDouble())
        if (mantissa >= 9.95) {
            exp += 1
            mantissa = abs / Math.pow(10.0, exp.toDouble())
        }
        val mantissaText = if (compact) {
            val rounded = kotlin.math.round(mantissa * 10.0) / 10.0
            if (rounded == kotlin.math.floor(rounded)) rounded.toLong().toString()
            else String.format(java.util.Locale.US, "%.1f", rounded)
        } else {
            String.format(java.util.Locale.US, "%.1f", mantissa)
        }
        return if (compact) {
            sign + mantissaText + "e" + exp
        } else {
            sign + mantissaText + "×10" + exp.toString().map { superscripts[it] ?: it }.joinToString("")
        }
    }

    /**
     * 密集卡片（小时、15 日）使用的紧凑格式：百万级以上用 M、十万级以上用 k，
     * 避免极端温度在华氏度下撑破固定列宽；其余与 [format] 完全一致。
     */
    fun formatCompact(valueC: Int, unit: TemperatureUnit = TemperatureUnit.CELSIUS): String {
        val shown = when (unit) {
            TemperatureUnit.CELSIUS -> valueC.toLong()
            TemperatureUnit.FAHRENHEIT -> (valueC * 9.0 / 5.0 + 32.0).roundToLong()
            TemperatureUnit.KELVIN -> (valueC + 273.15).roundToLong()
        }
        val suffix = unitSuffix(unit)
        val abs = abs(shown)
        val sign = if (shown < 0) "−" else ""
        if (abs >= 995_000L) {
            val m = abs / 1_000_000.0
            val body = if (m >= 10.0) {
                kotlin.math.round(m).toLong().toString()
            } else {
                val rounded = kotlin.math.round(m * 10.0) / 10.0
                if (rounded == kotlin.math.floor(rounded)) rounded.toLong().toString()
                else String.format(java.util.Locale.US, "%.1f", rounded)
            }
            return sign + body + "M$suffix"
        }
        if (abs >= 100_000L) {
            val k = kotlin.math.round(abs / 1000.0).toLong()
            return sign + grouped(k) + "k$suffix"
        }
        return format(valueC, unit)
    }

    private fun grouped(value: Long): String {
        val sign = if (value < 0) "−" else ""
        val digits = value.absoluteValue.toString()
        if (digits.length <= 3) return sign + digits
        val out = StringBuilder()
        val lead = digits.length % 3
        if (lead > 0) out.append(digits, 0, lead)
        var i = lead
        while (i < digits.length) {
            if (out.isNotEmpty()) out.append(',')
            out.append(digits, i, i + 3)
            i += 3
        }
        return sign + out.toString()
    }
}
