package com.xinghou.core.domain.climate

import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.WeatherAlert
import com.xinghou.core.model.WeatherGlyphKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProbabilityPolicyTest {

    private fun day(prob: Int?, calibrated: Boolean = false) = ForecastDay(
        label = "今天", condition = "晴", glyph = WeatherGlyphKind.SUN,
        lowC = 10, highC = 20, probability = prob, probabilityCalibrated = calibrated,
    )

    private fun hour(prob: Int?, calibrated: Boolean = false) = HourlyPoint(
        timeLabel = "现在", temperatureC = 18, glyph = WeatherGlyphKind.SUN,
        probability = prob, probabilityCalibrated = calibrated,
    )

    private fun alert(prob: Int?, calibrated: Boolean = false, persistent: Boolean = false, id: String = "a") =
        WeatherAlert(
            id = id, dedupeKey = id, title = "提示", severity = AlertSeverity.INFO,
            updatedAtMillis = 0L, probabilityPct = prob, body = "内容",
            probabilityCalibrated = calibrated, persistent = persistent,
        )

    @Test
    fun calibratedProbabilityFiltersAndClamps() {
        assertNull(calibratedProbability(62, false))
        assertNull(calibratedProbability(null, true))
        assertEquals(100, calibratedProbability(120, true))
        assertEquals(0, calibratedProbability(-3, true))
        assertEquals(62, calibratedProbability(62, true))
    }

    @Test
    fun modelSpecificAccessorsRequireCalibratedFlag() {
        assertNull(forecastProbability(day(70, false)))
        assertEquals(70, forecastProbability(day(70, true)))
        assertNull(hourlyProbability(hour(30, false)))
        assertEquals(30, hourlyProbability(hour(30, true)))
        assertNull(alertProbability(alert(50, false)))
        assertEquals(50, alertProbability(alert(50, true)))
        assertNull(alertProbability(alert(null, true)))
    }

    @Test
    fun instrumentProbabilityIgnoresPersistentAndUncalibratedAlerts() {
        val alerts = listOf(
            alert(88, calibrated = true, persistent = true, id = "persistent"),
            alert(30, calibrated = false, persistent = false, id = "uncal"),
            alert(45, calibrated = true, persistent = false, id = "cal"),
        )
        assertEquals(45, instrumentProbability(alerts, listOf(day(72, true))))
    }

    @Test
    fun instrumentProbabilityFallsBackToForecastThenNull() {
        assertEquals(55, instrumentProbability(emptyList(), listOf(day(20, false), day(55, true))))
        assertNull(instrumentProbability(listOf(alert(88, true, persistent = true)), listOf(day(40, false))))
        assertNull(instrumentProbability(emptyList(), emptyList()))
    }

    @Test
    fun probabilityDisplayTextFormatsNonNullOnly() {
        assertNull(probabilityDisplayText(null))
        assertEquals("概率 45%", probabilityDisplayText(45))
        assertEquals("概率 0%", probabilityDisplayText(-10))
        assertEquals("概率 100%", probabilityDisplayText(130))
    }
}
