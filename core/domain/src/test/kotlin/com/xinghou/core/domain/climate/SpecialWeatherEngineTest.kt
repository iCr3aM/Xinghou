package com.xinghou.core.domain.climate

import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SpecialWeatherEngineTest {
    private fun base(id: String) = CelestialBody(
        id = id,
        parentBodyId = id,
        parentNameZh = "测试",
        nameZh = "测试",
        nameEn = "Test",
        bodyType = BodyType.BLACK_HOLE,
        landable = false,
        primaryMetricLabel = "吸积流电子温度",
        temperatureKind = TemperatureKind.ACCRETION_PLASMA,
        locationName = "测试",
        condition = "监测中",
        temperatureC = 0,
        highC = 0,
        lowC = 0,
        environmentPill = EnvironmentPill("", PillKind.RADIATION),
        scene = SceneSpec(SceneKind.BLACK_HOLE, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        forecast15 = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        extremeTemperatureK = 1.0e10,
    )

    @Test
    fun all_18_profiles_generate_25_hourly_15_daily_and_extreme_temperature() {
        val ids = listOf(
            "bh_sgr_a","bh_m87","bh_cyg_x1","bh_ss433","quasar_3c273","star_betelgeuse","star_eta_carinae",
            "sn1987a","crab_nebula","cas_a","tycho_snr","sgr_1806_20","sgr_j1935_2154","titan","io",
            "enceladus","wasp_76b","cancri_55_e",
            "bh_grs1915","bh_v404_cyg","nova_rs_ophiuchi","nova_t_coronae_borealis",
            "sn1006","kepler_snr","crab_pulsar","triton","europa","ceres","kelt_9b","milky_way",
        )
        ids.forEach { id ->
            assertNotNull("profile $id", SpecialWeatherEngine.profileFor(id))
            val out = SpecialWeatherEngine.compute(base(id), Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
            assertEquals("$id hourly", 25, out.hourly.size)
            assertEquals("now", "现在", out.hourly[1].timeLabel)
            assertEquals("$id daily", 15, out.forecast15.size)
            assertEquals("$id forecast", 3, out.forecast.size)
            assertTrue("$id extreme", (out.extremeTemperatureK ?: 0.0) > 0.0)
            assertTrue("$id advice", out.advice.size == 6)
            assertTrue("$id icons", out.advice.map { it.icon }.distinct().size == 6)
            assertTrue("$id advice labels", out.advice.all { it.label.isNotBlank() && it.label.length <= 6 })
        }
    }

    @Test
    fun probability_objects_are_marked_and_uncalibrated_probability_is_null() {
        val out = SpecialWeatherEngine.compute(base("bh_sgr_a"), Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
        assertEquals("PROBABILITY", out.forecastKind)
        assertTrue(out.hourly.all { it.probability == null })
        assertTrue(out.forecast15.all { it.probability == null })
        assertTrue(out.alerts.any { it.kind == com.xinghou.core.model.HazardKind.WATCH && it.probabilityPct == null })
    }

    @Test
    fun titan_methane_rain_phase_reaches_risk_alert() {
        val out = SpecialWeatherEngine.compute(base("titan"), 0L)
        assertEquals("甲烷雨", out.condition)
        assertTrue(out.alerts.any { it.title == "甲烷雨风险" && it.kind == com.xinghou.core.model.HazardKind.RISK })
        assertTrue(out.metrics.precipProbabilityPct == null)
        assertTrue(out.hourly.all { it.probability == null })
    }

    @Test
    fun event_novae_never_fabricate_periodic_outburst_and_xray_binaries_stay_quiet() {
        val tCrbWindowMillis = (0.83 * 700800.0 * 3_600_000.0).toLong()
        val tCrb = SpecialWeatherEngine.compute(base("nova_t_coronae_borealis"), tCrbWindowMillis)
        assertTrue(tCrb.condition.contains("低态") || tCrb.condition.contains("宁静"))
        assertTrue((listOf(tCrb.condition) + tCrb.forecast15.map { it.condition }).none { it.contains("新星爆发") })

        val v404 = SpecialWeatherEngine.compute(base("bh_v404_cyg"), 0L)
        assertTrue(v404.condition == "吸积稳定")
        assertTrue((listOf(v404.condition) + v404.forecast15.map { it.condition }).none { it.contains("X 射线暴") })
        assertTrue(v404.alerts.any { it.kind == com.xinghou.core.model.HazardKind.WATCH })
    }

    @Test
    fun probability_objects_never_leak_uncalibrated_probability_text() {
        listOf("bh_sgr_a", "bh_m87", "quasar_3c273", "sgr_1806_20", "sgr_j1935_2154").forEach { id ->
            val out = SpecialWeatherEngine.compute(base(id), Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
            assertTrue("$id hourly", out.hourly.all { it.probability == null })
            assertTrue("$id forecast", out.forecast15.all { it.probability == null })
            assertTrue("$id metrics", out.metrics.precipProbabilityPct == null)
            assertTrue("$id alerts", out.alerts.all { it.probabilityPct == null })
            assertTrue("$id advice", out.advice.none { it.reason.contains("概率") || it.detail.contains("概率") })
            assertTrue("$id details", out.details.none { it.caption.contains("概率约") })
        }
    }

    @Test
    fun extreme_temperature_bounds_contain_current_temperature() {
        listOf("titan", "bh_sgr_a", "wasp_76b", "wasp_76b", "kelt_9b").distinct().forEach { id ->
            val out = SpecialWeatherEngine.compute(base(id), Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
            val cur = out.extremeTemperatureK ?: 0.0
            assertTrue("$id high", (out.extremeHighK ?: 0.0) >= cur)
            assertTrue("$id low", (out.extremeLowK ?: 0.0) <= cur)
        }
    }

    @Test
    fun profile_periods_and_event_kinds_match_documented_values() {
        assertEquals(3897.6, SpecialWeatherEngine.profileFor("bh_ss433")!!.periodHours, 0.01)
        assertEquals(156.0, SpecialWeatherEngine.profileFor("bh_v404_cyg")!!.periodHours, 0.01)
        assertEquals(382.68, SpecialWeatherEngine.profileFor("titan")!!.periodHours, 0.01)
        assertEquals(35.544, SpecialWeatherEngine.profileFor("kelt_9b")!!.periodHours, 0.01)
        assertEquals("EVENT", SpecialWeatherEngine.profileFor("nova_t_coronae_borealis")!!.forecastKind)
        assertEquals("EVENT", SpecialWeatherEngine.profileFor("nova_rs_ophiuchi")!!.forecastKind)
        assertEquals("DETERMINISTIC", SpecialWeatherEngine.profileFor("bh_v404_cyg")!!.forecastKind)
    }
}
