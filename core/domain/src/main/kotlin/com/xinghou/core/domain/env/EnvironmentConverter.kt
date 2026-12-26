package com.xinghou.core.domain.env

import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** 环境折算纯函数：温度、气压、重力、时间与通信时延换算与格式化。 */
object EnvironmentConverter {
    const val STANDARD_GRAVITY = 9.80665
    const val HPA_PER_ATM = 1013.25
    const val JULIAN_YEAR_SECONDS = 31557600.0
    private const val MAX_INPUT = 1e12

    fun celsiusToKelvin(c: Double): Double = c + 273.15

    fun celsiusToFahrenheit(c: Double): Double = c * 9.0 / 5.0 + 32.0

    fun fahrenheitToCelsius(f: Double): Double = (f - 32.0) * 5.0 / 9.0

    fun formatConvertedTemperatureC(valueC: Double, unit: TemperatureUnit): String =
        TemperatureFormatter.formatKelvin(celsiusToKelvin(valueC), unit)

    fun hpaToKpa(hpa: Double): Double = hpa / 10.0

    fun hpaToBar(hpa: Double): Double = hpa / 1000.0

    fun hpaToAtm(hpa: Double): Double = hpa / HPA_PER_ATM

    fun gravityRatio(localGravity: Double): Double = localGravity / STANDARD_GRAVITY

    fun equivalentWeightKg(earthMassKg: Double, localGravity: Double): Double? {
        if (!earthMassKg.isFinite() || !localGravity.isFinite()) return null
        if (earthMassKg < 0.0 || localGravity <= 0.0) return null
        return earthMassKg * localGravity / STANDARD_GRAVITY
    }

    fun earthDayToLocalDays(earthDays: Double, solarDayHours: Double): Double? {
        if (!earthDays.isFinite() || !solarDayHours.isFinite() || solarDayHours <= 0.0) return null
        return earthDays * 24.0 / solarDayHours
    }

    fun commDelayRoundTripSeconds(oneWaySeconds: Double): Double = 2.0 * oneWaySeconds

    fun formatDurationRange(secondsMin: Double?, secondsMax: Double?): String? {
        if (secondsMin == null || secondsMax == null) return null
        if (!secondsMin.isFinite() || !secondsMax.isFinite()) return null
        if (secondsMin < 0.0 || secondsMax < 0.0) return null
        val low = minOf(secondsMin, secondsMax)
        val high = maxOf(secondsMin, secondsMax)
        return when {
            high < 120.0 -> formatScaled(low, high, 1.0, " 秒")
            high < 180.0 * 60.0 -> formatScaled(low, high, 60.0, " 分钟")
            high < 96.0 * 3600.0 -> formatScaled(low, high, 3600.0, " 小时")
            high < 2.0 * 365.25 * 86400.0 -> formatScaled(low, high, 86400.0, " 天")
            else -> {
                val lowYears = low / JULIAN_YEAR_SECONDS
                val highYears = high / JULIAN_YEAR_SECONDS
                if (highYears >= 10000.0) {
                    val lowText = fixed(lowYears / 10000.0, 2)
                    val highText = fixed(highYears / 10000.0, 2)
                    if (lowText == highText) "约 $lowText 万年" else "约 $lowText–$highText 万年"
                } else {
                    val lowText = formatNumber(lowYears)
                    val highText = formatNumber(highYears)
                    if (lowText == highText) "约 $lowText 年" else "约 $lowText–$highText 年"
                }
            }
        }
    }

    fun parseSignedDecimal(input: String): Double? {
        val text = input.trim()
        if (text.isEmpty()) return null
        val value = text.toDoubleOrNull() ?: return null
        if (!value.isFinite() || abs(value) > MAX_INPUT) return null
        return value
    }

    fun parsePositiveDecimal(input: String): Double? {
        val value = parseSignedDecimal(input) ?: return null
        if (value < 0.0) return null
        return value
    }

    private fun formatScaled(low: Double, high: Double, divisor: Double, suffix: String): String {
        val lowText = formatNumber(low / divisor)
        val highText = formatNumber(high / divisor)
        return if (lowText == highText) "约 $lowText$suffix" else "约 $lowText–$highText$suffix"
    }

    private fun formatNumber(value: Double): String {
        if (!value.isFinite()) return "—"
        val magnitude = abs(value)
        return when {
            magnitude >= 10.0 -> value.roundToInt().toString()
            magnitude >= 1.0 -> fixed(value, 1)
            else -> fixed(value, 2)
        }
    }

    private fun fixed(value: Double, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", value).trimEnd('0').trimEnd('.')
}
