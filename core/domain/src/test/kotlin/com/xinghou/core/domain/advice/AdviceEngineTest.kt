package com.xinghou.core.domain.advice

import com.xinghou.core.domain.climate.ClimateEngine
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AdviceEngineTest {

    private val refEpoch = Instant.parse("2026-12-23T00:00:00Z").toEpochMilli()

    private fun adviceFor(spec: ClimateSpec, parentBodyId: String, bodyId: String, landable: Boolean = true) =
        ClimateEngine.compute(spec, refEpoch).let { snapshot ->
            AdviceEngine.advise(spec, snapshot, parentBodyId, bodyId, landable)
        }

    @Test
    fun every_model_returns_six_complete_advice_items() {
        val cases = listOf(
            Triple(ClimateSpec(model = ClimateModelKind.MARS, bodyId = "mars", latitudeDeg = 18.44, longitudeEastDeg = 77.45, tau = 0.42), "mars", "mars_029"),
            Triple(ClimateSpec(model = ClimateModelKind.MOON, bodyId = "moon", latitudeDeg = 0.0), "moon", "moon_017"),
            Triple(ClimateSpec(model = ClimateModelKind.MERCURY, bodyId = "mercury", latitudeDeg = 0.0, longitudeEastDeg = 0.0), "mercury", "mercury_010"),
            Triple(ClimateSpec(model = ClimateModelKind.VENUS, bodyId = "venus", referenceTempK = 737.0), "venus", "venus_010"),
            Triple(ClimateSpec(model = ClimateModelKind.GIANT, bodyId = "jupiter", referenceTempK = 165.0, reference01BarK = 112.0, latitudeAmpK = 3.0), "jupiter", "jupiter_044"),
            Triple(ClimateSpec(model = ClimateModelKind.SUN, bodyId = "sun", referenceTempK = 5772.0), "sun", "sun_photosphere_equator"),
            Triple(ClimateSpec(model = ClimateModelKind.PLUTO, bodyId = "pluto", latitudeDeg = 7.62, longitudeEastDeg = 183.22), "pluto", "pluto_001"),
            Triple(ClimateSpec(model = ClimateModelKind.DEEP_SEA, bodyId = "earth", referenceTempK = 276.15), "earth", "earth_mariana"),
            Triple(ClimateSpec(model = ClimateModelKind.EXOPLANET, bodyId = "exoplanet", referenceTempK = 261.5, tidallyLocked = true, orbitalPeriodDays = 6.1), "exoplanet", "exo_trappist_1e"),
            Triple(ClimateSpec(model = ClimateModelKind.EQUILIBRIUM, bodyId = "exoplanet", referenceTempK = 1209.0), "exoplanet", "exo_hd_189733b"),
            Triple(ClimateSpec(model = ClimateModelKind.EARTH, bodyId = "earth", latitudeDeg = 27.99, longitudeEastDeg = 86.93, elevationM = 8848.0, earthBaseHighC = -29.0, earthBaseLowC = -43.0), "earth", "earth_everest"),
        )
        cases.forEach { (spec, parent, bodyId) ->
            val advice = adviceFor(spec, parent, bodyId)
            assertEquals("$bodyId advice count", 6, advice.size)
            assertTrue("$bodyId advice labels", advice.all { it.label.isNotBlank() && it.label.length <= 6 })
            assertTrue("$bodyId advice text", advice.all { it.reason.isNotBlank() && it.detail.isNotBlank() })
            assertEquals("$bodyId icon diversity", 6, advice.map { it.icon }.distinct().size)
        }
    }

    @Test
    fun mars_dust_storm_advice_changes_to_protection() {
        val spec = ClimateSpec(
            model = ClimateModelKind.MARS, bodyId = "mars",
            latitudeDeg = 18.44, longitudeEastDeg = 77.45, tau = 0.42,
        )
        val storm = ClimateEngine.compute(spec, Instant.parse("2028-01-01T00:00:00Z").toEpochMilli())
        val advice = AdviceEngine.advise(spec, storm, "mars", "mars_029", true)
        assertTrue(advice.any { it.label == "防尘护具" })
        assertTrue(advice.none { it.label == "科考窗口" })
    }

    @Test
    fun deep_sea_advice_includes_pressure_and_low_temperature() {
        val spec = ClimateSpec(model = ClimateModelKind.DEEP_SEA, bodyId = "earth", referenceTempK = 276.15)
        val advice = adviceFor(spec, "earth", "earth_mariana")
        assertTrue(advice.any { it.label == "水压留意" })
        assertTrue(advice.any { it.label == "低温防护" })
    }

    @Test
    fun advice_text_uses_neutral_living_language() {
        val forbidden = listOf(
            "舱内", "任务表", "科考", "踏勘", "定位信标", "滤芯",
            "太阳能板", "生命维持", "耐压壳", "舱压", "月尘", "生活舱",
            "气密门", "屏蔽舱段", "散热回路", "采集", "样本",
        )
        val cases = listOf(
            Triple(ClimateSpec(model = ClimateModelKind.MARS, bodyId = "mars"), "mars", "mars_029"),
            Triple(ClimateSpec(model = ClimateModelKind.MOON, bodyId = "moon"), "moon", "moon_017"),
            Triple(ClimateSpec(model = ClimateModelKind.MERCURY, bodyId = "mercury"), "mercury", "mercury_010"),
            Triple(ClimateSpec(model = ClimateModelKind.DEEP_SEA, bodyId = "earth", referenceTempK = 276.15), "earth", "earth_mariana"),
            Triple(ClimateSpec(model = ClimateModelKind.EXOPLANET, bodyId = "exoplanet", tidallyLocked = true), "exoplanet", "exo_trappist_1e"),
        )
        cases.forEach { (spec, parent, bodyId) ->
            val advice = adviceFor(spec, parent, bodyId)
            val text = advice.joinToString(" ") { "${it.label} ${it.reason} ${it.detail}" }
            forbidden.forEach { term ->
                assertTrue("$bodyId should not contain $term", !text.contains(term))
            }
        }
    }
}
