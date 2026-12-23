package com.xinghou.core.domain

import com.xinghou.core.model.TemperatureUnit
import kotlin.math.absoluteValue
import kotlin.math.roundToLong

object TemperatureFormatter {
    /**
     * 统一使用数学负号 U+2212，避免与连字符混淆；正温度不带加号。
     * 摄氏度后缀为「°」，华氏度为「°F」；绝对值 ≥ 10000 时加千分位逗号（如 14,999,727°）。
     */
    fun formatCelsius(value: Int): String = format(value, TemperatureUnit.CELSIUS)

    fun format(valueC: Int, unit: TemperatureUnit = TemperatureUnit.CELSIUS): String {
        val shown = when (unit) {
            TemperatureUnit.CELSIUS -> valueC.toLong()
            TemperatureUnit.FAHRENHEIT -> (valueC * 9.0 / 5.0 + 32.0).roundToLong()
        }
        val suffix = if (unit == TemperatureUnit.FAHRENHEIT) "°F" else "°"
        return grouped(shown) + suffix
    }

    /**
     * 密集卡片（小时、15 日）使用的紧凑格式：百万级以上用 M、十万级以上用 k，
     * 避免极端温度在华氏度下撑破固定列宽；其余与 [format] 完全一致。
     */
    fun formatCompact(valueC: Int, unit: TemperatureUnit = TemperatureUnit.CELSIUS): String {
        val shown = when (unit) {
            TemperatureUnit.CELSIUS -> valueC.toLong()
            TemperatureUnit.FAHRENHEIT -> (valueC * 9.0 / 5.0 + 32.0).roundToLong()
        }
        val suffix = if (unit == TemperatureUnit.FAHRENHEIT) "°F" else "°"
        val abs = kotlin.math.abs(shown)
        val sign = if (shown < 0) "−" else ""
        if (abs >= 1_000_000L) {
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
