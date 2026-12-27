package com.xinghou.core.domain.climate

import com.xinghou.core.domain.alerts.AlertEngine
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import com.xinghou.core.model.WindUnit
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtmosphericDepthTest {
    private val refEpoch = Instant.parse("2026-12-23T06:00:00Z").toEpochMilli()

    @Test
    fun `earth seeded point yields structured wind pressure visibility yesterday and alerts`() {
        val spec = ClimateSpec(
            model = ClimateModelKind.EARTH,
            bodyId = "earth_everest",
            latitudeDeg = 27.99,
            longitudeEastDeg = 86.93,
            elevationM = 8848.0,
            earthBaseTempC = -33.0,
            earthBaseHighC = -29.0,
            earthBaseLowC = -43.0,
            prevailingWindDeg = 135,
            windBaseMps = 2.2,
            windVariability = 0.3,
            humidityBasePct = 22.0,
            precipBaseProbPct = 18.0,
            cloudBasePct = 45.0,
            uvBase = 9.0,
            pressureBaseHpa = 331.0,
            weatherSeed = 42,
        )
        val s = ClimateEngine.compute(spec, refEpoch)
        assertEquals(25, s.hourly.size)
        assertTrue(s.hourly.all { it.wind != null && it.wind!!.unit == WindUnit.MPS })
        assertTrue(s.hourly.any { it.wind!!.directionDeg != null })
        assertNotNull(s.wind)
        assertNotNull(s.metrics.pressureHpa)
        assertEquals(331.0, s.metrics.pressureHpa!!, 3.0)
        assertNotNull(s.metrics.pressureText)
        assertNotNull(s.metrics.visibilityKm)
        assertNotNull(s.metrics.uvIndex)
        assertNotNull(s.metrics.humidityPct)
        assertNotNull(s.yesterday)
        assertNotNull(s.alertInput?.yesterdayLowC)
        assertTrue(s.alertInput?.yesterdayLowC != null)
        assertTrue(s.alertInput?.forecastHighsC?.size == 15)
        assertTrue(s.forecast15.all { it.wind != null && !it.windText.isNullOrBlank() })
        assertTrue(s.forecast15.all { it.probability in 0..100 })
        assertTrue(s.forecast15.any { it.condition.contains("雨") || it.condition.contains("雪") || it.condition.contains("晴") })
    }

    @Test
    fun `seeded earth can reach rain or snow states deterministically`() {
        val spec = ClimateSpec(
            model = ClimateModelKind.EARTH,
            bodyId = "earth_rain_test",
            latitudeDeg = 23.0,
            longitudeEastDeg = 113.0,
            earthBaseTempC = 20.0,
            earthBaseHighC = 25.0,
            earthBaseLowC = 15.0,
            precipBaseProbPct = 70.0,
            weatherSeed = 7,
        )
        val conditions = (0L..20L).map { day ->
            ClimateEngine.compute(spec, refEpoch + day * 86_400_000L).condition
        }
        assertTrue("expected rain/snow reachable: $conditions", conditions.any { it.contains("雨") || it.contains("雪") })
        val again = ClimateEngine.compute(spec, refEpoch).condition
        assertEquals(again, ClimateEngine.compute(spec, refEpoch).condition)
    }

    @Test
    fun `airless and sun bodies keep unavailable metrics null`() {
        val moon = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.MOON, bodyId = "moon_017", latitudeDeg = 0.0,
                prevailingWindDeg = null, windBaseMps = 0.0, pressureBaseHpa = null, weatherSeed = 11),
            refEpoch,
        )
        assertNull(moon.metrics.pressureHpa)
        assertNull(moon.metrics.visibilityKm)
        assertNull(moon.metrics.humidityPct)
        assertEquals("无风", moon.wind?.displayText())
        assertNotNull(moon.yesterday)
        val sun = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.SUN, bodyId = "sun_photosphere_equator", referenceTempK = 5772.0),
            refEpoch,
        )
        assertNull(sun.metrics.pressureHpa)
        assertEquals(WindUnit.KM_S, sun.wind?.unit)
    }

    @Test
    fun `special engine emits structured metrics and timezone-aware hourly labels`() {
        val base = com.xinghou.core.model.CelestialBody(
            id = "titan",
            nameZh = "土卫六",
            nameEn = "Titan",
            bodyType = com.xinghou.core.model.BodyType.MOON,
            landable = true,
            primaryMetricLabel = "地表温度",
            temperatureKind = com.xinghou.core.model.TemperatureKind.SURFACE,
            locationName = "土卫六",
            condition = "甲烷云",
            temperatureC = 0,
            highC = 0,
            lowC = 0,
            environmentPill = com.xinghou.core.model.EnvironmentPill("甲烷 循环", com.xinghou.core.model.PillKind.WIND),
            scene = com.xinghou.core.model.SceneSpec(
                com.xinghou.core.model.SceneKind.TITAN, 0xFF141821, 0xFF1C212C, 0xFF0E1117,
                0xFF0E1117, 0xFF0E1117, 0xFF7FE3D2, 0xFF7FE3D2, 0xFF7FE3D2,
            ),
            forecast = emptyList(),
            hourly = emptyList(),
            details = listOf(com.xinghou.core.model.DetailMetric("温度口径", "地表温度", "")),
            advice = emptyList(),
        )
        val out = SpecialWeatherEngine.compute(base, refEpoch)
        assertNotNull(out.wind)
        assertNotNull(out.metrics)
        assertNotNull(out.yesterday)
        assertTrue(out.hourly.all { it.timeLabel == "现在" || it.timeLabel.matches(Regex("\\d{2}:00")) })
        assertEquals(out.hourly[1].timeLabel, "现在")
        assertNull(out.wind?.directionDeg)
    }

    @Test
    fun `alert engine triggers deterministic deduplicated alerts and respects null inputs`() {
        val storm = com.xinghou.core.model.AlertInput(
            bodyId = "mars_029", parentBodyId = "mars", condition = "尘暴",
            temperatureC = -40, highC = -30, lowC = -60, dustLevel = 1f, dustTau = 4.0,
            visibilityKm = 5.0, wind = com.xinghou.core.model.WindInfo(7.4, WindUnit.MPS, 270),
            localHour = 12,
        )
        val alerts = AlertEngine.generate(storm, refEpoch)
        assertTrue(alerts.any { it.title.contains("沙尘") && it.severity == AlertSeverity.WARN && it.kind == com.xinghou.core.model.HazardKind.RISK })
        assertTrue(alerts.all { it.probabilityPct == null })
        assertEquals(alerts.map { it.dedupeKey }.distinct().size, alerts.size)
        assertEquals(alerts.size, AlertEngine.generate(storm, refEpoch + 1000).size)

        val calm = storm.copy(dustTau = 0.4, dustLevel = 0f, lowC = -30, visibilityKm = 55.0)
        assertTrue(AlertEngine.generate(calm, refEpoch).none { it.title.contains("沙尘") })

        val earth = com.xinghou.core.model.AlertInput(
            bodyId = "earth_everest", parentBodyId = "earth", condition = "中雨",
            temperatureC = 8, highC = 10, lowC = 6, precipProbabilityPct = 80,
            wind = com.xinghou.core.model.WindInfo(12.0, WindUnit.MPS, 135), localHour = 9,
        )
        val earthAlerts = AlertEngine.generate(earth, refEpoch)
        assertTrue(earthAlerts.any { it.title.contains("降水") && it.kind == com.xinghou.core.model.HazardKind.RISK })
        assertTrue(earthAlerts.any { it.title.contains("大风") && it.kind == com.xinghou.core.model.HazardKind.WARNING })
        assertTrue(earthAlerts.all { it.probabilityPct == null })
    }
}
