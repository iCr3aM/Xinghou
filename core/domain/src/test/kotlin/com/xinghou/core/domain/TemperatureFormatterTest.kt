package com.xinghou.core.domain

import com.xinghou.core.model.TemperatureUnit
import org.junit.Assert.assertEquals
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
        assertEquals("14,999,727°", TemperatureFormatter.formatCelsius(14999727))
        assertEquals("26,999,541°F", TemperatureFormatter.format(14999727, TemperatureUnit.FAHRENHEIT))
        assertEquals("−1,234,567°", TemperatureFormatter.formatCelsius(-1234567))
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
    fun advicePlaceholderResolvesWithSelectedUnit() {
        assertEquals("最低 −73°", TemperatureFormatter.formatAdviceText("最低 {{T:-73}}", TemperatureUnit.CELSIUS))
        assertEquals("最低 −99°F", TemperatureFormatter.formatAdviceText("最低 {{T:-73}}", TemperatureUnit.FAHRENHEIT))
        assertEquals("最低 200K", TemperatureFormatter.formatAdviceText("最低 {{T:-73}}", TemperatureUnit.KELVIN))
    }
}
