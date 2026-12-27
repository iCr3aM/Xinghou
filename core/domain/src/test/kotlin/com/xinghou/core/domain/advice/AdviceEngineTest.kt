package com.xinghou.core.domain.advice

import com.xinghou.core.domain.climate.ClimateEngine
import com.xinghou.core.domain.climate.SpecialWeatherEngine
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AdviceEngineTest {

    private val refEpoch = Instant.parse("2026-12-23T00:00:00Z").toEpochMilli()

    private fun adviceFor(spec: ClimateSpec, parentBodyId: String, bodyId: String, landable: Boolean = true) =
        ClimateEngine.compute(spec, refEpoch).let { snapshot ->
            AdviceEngine.advise(spec, snapshot, parentBodyId, bodyId, landable)
        }

    /** 覆盖全部 ClimateModelKind 的规格样本。 */
    private val allModelCases = listOf(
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
        Triple(ClimateSpec(model = ClimateModelKind.EARTH, bodyId = "earth", latitudeDeg = 28.0, longitudeEastDeg = 113.0, earthBaseHighC = 18.0, earthBaseLowC = 9.0), "earth", "earth_temperate"),
    )

    @Test
    fun every_model_returns_six_complete_advice_items() {
        allModelCases.forEach { (spec, parent, bodyId) ->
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

    /** 生活/旅行文案禁词表：设备、平台、科考作业与新文案易复发的词汇。 */
    private val forbiddenTerms = listOf(
        // 科考/任务
        "科考", "任务表", "踏勘", "作业", "采集", "样本", "采样",
        // 设备/平台/载具
        "设备", "平台", "传感器", "接地", "降载", "数据回传", "回传", "中继天线", "中继",
        "太阳能板", "滤芯", "定位信标", "散热", "隔热瓦", "保温层", "温控服",
        // 舱/耐压/屏蔽/维持
        "舱内", "舱压", "生活舱", "气密门", "屏蔽舱段", "屏蔽", "耐压", "生命维持", "供氧",
        "防护装具", "呼吸模块", "月尘", "观测平台", "隔离区",
    )

    private fun fullText(advice: List<com.xinghou.core.model.LifeAdvice>): String =
        advice.joinToString(" ") { "${it.label} ${it.reason} ${it.detail}" }

    @Test
    fun advice_text_uses_neutral_living_language_for_every_model() {
        allModelCases.forEach { (spec, parent, bodyId) ->
            val text = fullText(adviceFor(spec, parent, bodyId))
            forbiddenTerms.forEach { term ->
                assertTrue("$bodyId should not contain $term: found in \"$text\"", !text.contains(term))
            }
        }
    }

    @Test
    fun special_engine_advice_uses_neutral_living_language_for_every_profile() {
        val ids = listOf(
            "bh_sgr_a", "bh_m87", "bh_cyg_x1", "bh_ss433", "quasar_3c273", "star_betelgeuse", "star_eta_carinae",
            "sn1987a", "crab_nebula", "cas_a", "tycho_snr", "sgr_1806_20", "sgr_j1935_2154", "titan", "io",
            "enceladus", "wasp_76b", "cancri_55_e", "bh_grs1915", "bh_v404_cyg", "nova_rs_ophiuchi",
            "nova_t_coronae_borealis", "sn1006", "kepler_snr", "crab_pulsar", "triton", "europa", "ceres",
            "kelt_9b", "k2_141b", "milky_way",
        )
        ids.forEach { id ->
            val profile = SpecialWeatherEngine.profileFor(id)
            assertTrue("profile $id exists", profile != null)
            val base = com.xinghou.core.model.CelestialBody(
                id = id, parentBodyId = id, parentNameZh = "测试", nameZh = "测试", nameEn = "Test",
                bodyType = com.xinghou.core.model.BodyType.BLACK_HOLE, landable = false,
                primaryMetricLabel = "温度", temperatureKind = com.xinghou.core.model.TemperatureKind.ACCRETION_PLASMA,
                locationName = "测试", condition = "监测中", temperatureC = 0, highC = 0, lowC = 0,
                environmentPill = com.xinghou.core.model.EnvironmentPill("", com.xinghou.core.model.PillKind.RADIATION),
                scene = com.xinghou.core.model.SceneSpec(com.xinghou.core.model.SceneKind.BLACK_HOLE, 0, 0, 0, 0, 0, 0, 0, 0),
                forecast = emptyList(), forecast15 = emptyList(), hourly = emptyList(),
                details = emptyList(), advice = emptyList(), extremeTemperatureK = 1.0e10,
            )
            val out = SpecialWeatherEngine.compute(base, refEpoch)
            assertEquals("$id advice count", 6, out.advice.size)
            assertEquals("$id icon diversity", 6, out.advice.map { it.icon }.distinct().size)
            val text = fullText(out.advice)
            forbiddenTerms.forEach { term ->
                assertTrue("$id should not contain $term: found in \"$text\"", !text.contains(term))
            }
        }
    }

    @Test
    fun special_engine_categories_have_distinct_advice_logic() {
        // Titan 是浓密大气卫星，不应出现黑洞/遗迹类天体的“辐射/激波”话术
        val titan = baseAdviceText("titan")
        assertTrue("titan mentions methane", titan.contains("甲烷"))
        assertTrue("titan must not mention shock", !titan.contains("激波"))
        assertTrue("titan must not mention radiation", !titan.contains("辐射"))

        // 各类别建议互不相同（至少覆盖：黑洞、磁星、遗迹、脉冲星、恒星风、
        // Titan、火山卫星、冰卫星、铁雨、岩浆海、银河系、冰矮星）
        val texts = setOf(
            baseAdviceText("bh_sgr_a"), baseAdviceText("sgr_1806_20"), baseAdviceText("sn1987a"),
            baseAdviceText("crab_pulsar"), baseAdviceText("star_betelgeuse"), baseAdviceText("titan"),
            baseAdviceText("io"), baseAdviceText("enceladus"), baseAdviceText("wasp_76b"),
            baseAdviceText("cancri_55_e"), baseAdviceText("milky_way"), baseAdviceText("ceres"),
        )
        assertEquals("distinct category advice sets", 12, texts.size)
    }

    private fun baseAdviceText(id: String): String {
        val profile = SpecialWeatherEngine.profileFor(id) ?: error("profile $id missing")
        val base = com.xinghou.core.model.CelestialBody(
            id = id, parentBodyId = id, parentNameZh = "测试", nameZh = "测试", nameEn = "Test",
            bodyType = com.xinghou.core.model.BodyType.BLACK_HOLE, landable = false,
            primaryMetricLabel = "温度", temperatureKind = com.xinghou.core.model.TemperatureKind.ACCRETION_PLASMA,
            locationName = "测试", condition = "监测中", temperatureC = 0, highC = 0, lowC = 0,
            environmentPill = com.xinghou.core.model.EnvironmentPill("", com.xinghou.core.model.PillKind.RADIATION),
            scene = com.xinghou.core.model.SceneSpec(com.xinghou.core.model.SceneKind.BLACK_HOLE, 0, 0, 0, 0, 0, 0, 0, 0),
            forecast = emptyList(), forecast15 = emptyList(), hourly = emptyList(),
            details = emptyList(), advice = emptyList(), extremeTemperatureK = 1.0e10,
        )
        val out = SpecialWeatherEngine.compute(base, refEpoch)
        assertEquals("$id advice count", 6, out.advice.size)
        return fullText(out.advice)
    }

    @Test
    fun advice_varies_between_day_and_night() {
        // 相隔 12 小时的两个时刻，中低纬点位应分别落在昼/夜两侧
        val dayEpoch = Instant.parse("2026-12-23T12:00:00Z").toEpochMilli()
        val nightEpoch = Instant.parse("2026-12-24T00:00:00Z").toEpochMilli()
        val earthSpec = ClimateSpec(
            model = ClimateModelKind.EARTH, bodyId = "earth",
            latitudeDeg = 28.0, longitudeEastDeg = 113.0,
            earthBaseHighC = 18.0, earthBaseLowC = 9.0,
        )
        val marsSpec = ClimateSpec(
            model = ClimateModelKind.MARS, bodyId = "mars",
            latitudeDeg = 18.44, longitudeEastDeg = 77.45, tau = 0.42,
        )
        val moonSpec = ClimateSpec(model = ClimateModelKind.MOON, bodyId = "moon", latitudeDeg = 0.0)

        val daySnapshot = ClimateEngine.compute(earthSpec, dayEpoch)
        val nightSnapshot = ClimateEngine.compute(earthSpec, nightEpoch)
        assertNotEquals(
            "earth day/night astronomy must differ",
            daySnapshot.astronomy.isDay, nightSnapshot.astronomy.isDay,
        )
        assertNotEquals("earth advice changes with day/night",
            fullText(AdviceEngine.advise(earthSpec, daySnapshot, "earth", "earth_020", true)),
            fullText(AdviceEngine.advise(earthSpec, nightSnapshot, "earth", "earth_020", true)),
        )

        val marsDay = ClimateEngine.compute(marsSpec, dayEpoch)
        val marsNight = ClimateEngine.compute(marsSpec, nightEpoch)
        assertNotEquals(
            "mars day/night astronomy must differ",
            marsDay.astronomy.isDay, marsNight.astronomy.isDay,
        )
        assertNotEquals("mars advice changes with day/night",
            fullText(AdviceEngine.advise(marsSpec, marsDay, "mars", "mars_029", true)),
            fullText(AdviceEngine.advise(marsSpec, marsNight, "mars", "mars_029", true)),
        )

        // 月球昼夜更替慢，在 30 天窗口内确定性地找到昼/夜两个时刻
        val hours = 0L until 720L
        val moonDayEpoch = hours.map { dayEpoch + it * 3_600_000L }.first { ClimateEngine.compute(moonSpec, it).astronomy.isDay }
        val moonNightEpoch = hours.map { dayEpoch + it * 3_600_000L }.first { !ClimateEngine.compute(moonSpec, it).astronomy.isDay }
        assertNotEquals("moon day/night epochs must differ", moonDayEpoch, moonNightEpoch)
        val moonDay = ClimateEngine.compute(moonSpec, moonDayEpoch)
        val moonNight = ClimateEngine.compute(moonSpec, moonNightEpoch)
        assertNotEquals("moon advice changes with day/night",
            fullText(AdviceEngine.advise(moonSpec, moonDay, "moon", "moon_017", true)),
            fullText(AdviceEngine.advise(moonSpec, moonNight, "moon", "moon_017", true)),
        )
    }
}
