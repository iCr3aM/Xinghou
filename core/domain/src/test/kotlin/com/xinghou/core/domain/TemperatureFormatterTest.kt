package com.xinghou.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TemperatureFormatterTest {
    @Test
    fun formatsPositiveAndNegativeTemperatures() {
        assertEquals("26°", TemperatureFormatter.formatCelsius(26))
        assertEquals("−63°", TemperatureFormatter.formatCelsius(-63))
        assertEquals("0°", TemperatureFormatter.formatCelsius(0))
    }
}