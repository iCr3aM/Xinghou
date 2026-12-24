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
    fun probability_objects_are_marked_and_have_probability() {
        val out = SpecialWeatherEngine.compute(base("bh_sgr_a"), Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
        assertEquals("PROBABILITY", out.forecastKind)
        assertNotNull(out.hourly[1].probability)
        assertTrue(out.hourly[1].probability!! in 1..100)
    }
}
