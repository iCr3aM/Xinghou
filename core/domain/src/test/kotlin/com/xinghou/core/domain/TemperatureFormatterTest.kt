package com.xinghou.core.domain

import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemperatureFormatterTest {
    @Test
    fun formatsPositiveAndNegativeTemperatures() {
        assertEquals("26°", TemperatureFormatter.formatCelsius(26))
        assertEquals("−63°", TemperatureFormatter.formatCelsius(-63))
        assertEquals("0°", TemperatureFormatter.formatCelsius(0))
    }

    @Test
    fun convertsCelsiusToFahrenheit() {
        assertEquals("32°F", TemperatureFormatter.format(0, TemperatureUnit.FAHRENHEIT))
        assertEquals("212°F", TemperatureFormatter.format(100, TemperatureUnit.FAHRENHEIT))
        assertEquals("−40°F", TemperatureFormatter.format(-40, TemperatureUnit.FAHRENHEIT))
        assertEquals("−409°F", TemperatureFormatter.format(-245, TemperatureUnit.FAHRENHEIT))
    }

    @Test
    fun groupsLargeNumbersWithThousandsCommas() {
        assertEquals("5,499°", TemperatureFormatter.formatCelsius(5499))
        assertEquals("26,978°F", TemperatureFormatter.format(14970, TemperatureUnit.FAHRENHEIT))
        assertEquals("−1,234°", TemperatureFormatter.formatCelsius(-1234))
    }

    @Test
    fun extremeValuesSwitchToScientificNotationAutomatically() {
        // 太阳核心 1.5×10⁷ °C 量级自动科学计数，不再输出超长数字
        assertEquals("1.5×10⁷°", TemperatureFormatter.formatCelsius(14999727))
        assertEquals("2.7×10⁷°F", TemperatureFormatter.format(14999727, TemperatureUnit.FAHRENHEIT))
        assertEquals("1.5×10⁷K", TemperatureFormatter.format(14999727, TemperatureUnit.KELVIN))
        assertEquals("−1.2×10⁶°", TemperatureFormatter.formatCelsius(-1234567))
        // 紧凑口径保持 M/k 记法
        assertEquals("15M°", TemperatureFormatter.formatCompact(14999727, TemperatureUnit.CELSIUS))
    }

    @Test
    fun compactFormat_keepsDenseCardsWithinColumnForCelsiusAndFahrenheit() {
        assertEquals("−107°", TemperatureFormatter.formatCompact(-107, TemperatureUnit.CELSIUS))
        assertEquals("−161°F", TemperatureFormatter.formatCompact(-107, TemperatureUnit.FAHRENHEIT))
        assertEquals("9,930°F", TemperatureFormatter.formatCompact(5499, TemperatureUnit.FAHRENHEIT))
        assertEquals("15M°", TemperatureFormatter.formatCompact(14999727, TemperatureUnit.CELSIUS))
        assertEquals("27M°F", TemperatureFormatter.formatCompact(14999727, TemperatureUnit.FAHRENHEIT))
        assertEquals("−15M°", TemperatureFormatter.formatCompact(-14999727, TemperatureUnit.CELSIUS))
    }

    @Test
    fun unitTogglesBetweenCelsiusFahrenheitAndKelvin() {
        assertEquals(TemperatureUnit.FAHRENHEIT, TemperatureUnit.CELSIUS.toggled())
        assertEquals(TemperatureUnit.KELVIN, TemperatureUnit.FAHRENHEIT.toggled())
        assertEquals(TemperatureUnit.CELSIUS, TemperatureUnit.KELVIN.toggled())
        assertEquals("273K", TemperatureFormatter.format(0, TemperatureUnit.KELVIN))
    }

    @Test
    fun extremeKelvinUsesScientificNotationAndUnitConversion() {
        assertEquals("1.0×10¹⁰°", TemperatureFormatter.formatKelvin(1.0e10, TemperatureUnit.CELSIUS))
        assertEquals("1.0×10¹⁰K", TemperatureFormatter.formatKelvin(1.0e10, TemperatureUnit.KELVIN))
        assertEquals("3,600K", TemperatureFormatter.formatKelvin(3600.0, TemperatureUnit.KELVIN))
        assertEquals("3.3×10⁷°", TemperatureFormatter.formatKelvin(3.3e7, TemperatureUnit.CELSIUS))
        assertEquals("1e10K", TemperatureFormatter.formatKelvin(1.0e10, TemperatureUnit.KELVIN, compact = true))
    }

    @Test
    fun kelvinDerivedTemperaturesRoundToWholeNumbers() {
        // 土卫二 79 K → −194.15°C 应显示整数，不出现 −194.2°
        assertEquals("−194°", TemperatureFormatter.formatKelvin(79.0, TemperatureUnit.CELSIUS))
        // 土卫六 93.7 K → 显示 94 K / −179°
        assertEquals("94K", TemperatureFormatter.formatKelvin(93.7, TemperatureUnit.KELVIN))
        assertEquals("−179°", TemperatureFormatter.formatKelvin(93.7, TemperatureUnit.CELSIUS))
        assertEquals("0°", TemperatureFormatter.formatKelvin(273.15, TemperatureUnit.CELSIUS))
        assertTrue(TemperatureFormatter.formatKelvin(79.0, TemperatureUnit.CELSIUS).none { it == '.' })
        assertTrue(TemperatureFormatter.formatKelvin(79.0, TemperatureUnit.FAHRENHEIT).none { it == '.' })
    }

    @Test
    fun advicePlaceholderResolvesWithSelectedUnit() {
        assertEquals("最低 −73°", TemperatureFormatter.formatAdviceText("最低 {{T:-73}}", TemperatureUnit.CELSIUS))
        assertEquals("最低 −99°F", TemperatureFormatter.formatAdviceText("最低 {{T:-73}}", TemperatureUnit.FAHRENHEIT))
        assertEquals("最低 200K", TemperatureFormatter.formatAdviceText("最低 {{T:-73}}", TemperatureUnit.KELVIN))
    }

    /** 构造一个携带 K 本征温度的特殊天体，验证换算口径。 */
    private fun specialBody(tempK: Double) = com.xinghou.core.model.CelestialBody(
        id = "bh_test",
        nameZh = "测试黑洞",
        nameEn = "Test BH",
        bodyType = com.xinghou.core.model.BodyType.BLACK_HOLE,
        landable = false,
        primaryMetricLabel = "吸积流电子温度",
        temperatureKind = com.xinghou.core.model.TemperatureKind.ACCRETION_PLASMA,
        locationName = "测试",
        condition = "监测中",
        temperatureC = 0,
        highC = 0,
        lowC = 0,
        environmentPill = com.xinghou.core.model.EnvironmentPill("测试", com.xinghou.core.model.PillKind.RADIATION),
        scene = com.xinghou.core.model.SceneSpec(com.xinghou.core.model.SceneKind.BLACK_HOLE, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        extremeTemperatureK = tempK,
        extremeHighK = tempK,
        extremeLowK = tempK,
    )

    @Test
    fun extremeBodyTemperatureFollowsSelectedUnitWithoutKelvinFallback() {
        val body = specialBody(1.0e10)
        assertEquals("1.0×10¹⁰°", TemperatureFormatter.formatBody(body, TemperatureUnit.CELSIUS))
        assertEquals("1.8×10¹⁰°F", TemperatureFormatter.formatBodyHigh(body, TemperatureUnit.FAHRENHEIT))
        assertEquals("1.0×10¹⁰K", TemperatureFormatter.formatBodyLow(body, TemperatureUnit.KELVIN))
        // 华氏换算：1e10 K → (1e10−273.15)×9/5+32 ≈ 1.8×10¹⁰
        assertEquals("1.0×10¹⁰°", TemperatureFormatter.formatBody(body)) // 默认 °C 不再回退 K
    }
}
