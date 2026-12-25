package com.xinghou.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProbabilityFieldDefaultTest {

    private fun alert(): WeatherAlert = WeatherAlert(
        id = "a1",
        dedupeKey = "k1",
        title = "大风提示",
        severity = AlertSeverity.NOTICE,
        updatedAtMillis = 1_000L,
        probabilityPct = 66,
        body = "阵风增强",
    )

    @Test
    fun newFieldsDefaultToFalseWithNamedConstruction() {
        val day = ForecastDay(
            label = "今天",
            condition = "小雨",
            glyph = WeatherGlyphKind.RAIN,
            lowC = 12,
            highC = 19,
            probability = 72,
        )
        val hour = HourlyPoint(
            timeLabel = "现在",
            temperatureC = 18,
            glyph = WeatherGlyphKind.CLOUD,
            probability = 35,
        )
        val alert = alert()
        assertFalse(day.probabilityCalibrated)
        assertFalse(hour.probabilityCalibrated)
        assertFalse(alert.probabilityCalibrated)
        assertEquals(72, day.probability)
        assertEquals(35, hour.probability)
        assertEquals(66, alert.probabilityPct)
    }

    @Test
    fun oldPositionalConstructorsRemainSourceCompatible() {
        val wind = WindInfo(3.5, WindUnit.MPS, 90)
        val day = ForecastDay(
            "明天", "12/26", "多云", WeatherGlyphKind.CLOUD, 8, 16,
            "晴", WeatherGlyphKind.MOON, null, "东北风", null, null, 40, wind,
        )
        val hour = HourlyPoint(
            "13:00", 15, WeatherGlyphKind.CLOUD_SUN, null, 20, wind, 20, 0.0, 30,
        )
        val alert = WeatherAlert(
            "a2", "k2", "沙尘提示", AlertSeverity.WARN, 2_000L,
            null, null, "今晚", null, "浮尘", "减少外出",
            HazardKind.RISK, HazardCategory.ENVIRONMENT, AlertCertainty.LIKELY, false,
        )
        assertFalse(day.probabilityCalibrated)
        assertFalse(hour.probabilityCalibrated)
        assertFalse(alert.probabilityCalibrated)
        assertEquals(wind, day.wind)
        assertEquals(30, hour.cloudCoverPct)
        assertFalse(alert.persistent)
    }

    @Test
    fun calibratedFlagCanBeExplicitlySetAndCopied() {
        val day = ForecastDay("今天", condition = "晴", glyph = WeatherGlyphKind.SUN, lowC = 18, highC = 26)
        val calibrated = day.copy(probability = 55, probabilityCalibrated = true)
        assertTrue(calibrated.probabilityCalibrated)
        assertTrue(calibrated.copy().probabilityCalibrated)
        assertFalse(day.probabilityCalibrated)

        val hour = HourlyPoint("现在", 20, WeatherGlyphKind.SUN, probabilityCalibrated = true)
        assertTrue(hour.probabilityCalibrated)
        val alert = alert().copy(probabilityCalibrated = true)
        assertTrue(alert.probabilityCalibrated)
    }
}
