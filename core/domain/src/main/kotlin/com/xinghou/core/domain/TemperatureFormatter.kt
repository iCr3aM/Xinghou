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
