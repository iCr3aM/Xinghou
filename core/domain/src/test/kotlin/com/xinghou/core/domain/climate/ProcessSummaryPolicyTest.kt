package com.xinghou.core.domain.climate

import com.xinghou.core.model.AtmosphericMetrics
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.WindInfo
import com.xinghou.core.model.WindUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessSummaryPolicyTest {

    private val forbidden = listOf(
        "模" + "拟", "模" + "型", "预" + "估", "估" + "算", "参" + "考" + "层",
        "规" + "则", "机" + "制", "系" + "统", "气" + "闸", "装" + "备", "科" + "考",
        "快" + "照", "情" + "景", "星候" + "预警", "降水概率",
    )

    private fun body(
        id: String = "earth_test",
        parentBodyId: String = "earth",
        condition: String = "小雨",
        metrics: AtmosphericMetrics = AtmosphericMetrics(),
        wind: WindInfo? = null,
    ) = CelestialBody(
        id = id, parentBodyId = parentBodyId, nameZh = "测试地", nameEn = "Test",
        bodyType = BodyType.PLANET, landable = true, primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE, locationName = "测试区",
        condition = condition, temperatureC = 18, highC = 21, lowC = 14,
        environmentPill = EnvironmentPill("晴", PillKind.SUNLIGHT),
        scene = SceneSpec(
            SceneKind.EARTH_NIGHT_CLOUD, 0xFF000001, 0xFF000002, 0xFF000003,
            0xFF000004, 0xFF000005, 0xFF000006, 0xFF000007, 0xFF000008,
        ),
        forecast = emptyList(), hourly = emptyList(), details = emptyList(), advice = emptyList(),
        metrics = metrics, wind = wind,
    )

    private fun assertClean(s: ProcessSummary) {
        for (text in listOf(s.title, s.headline, s.caption)) {
            for (w in forbidden) assertFalse("出现禁词 $w: $text", text.contains(w))
            assertFalse("含 U+00B7", text.contains('\u00B7'))
        }
    }

    @Test
    fun earthHighPrecipProbabilityShowsNeutralConditionAndCloudVisibilityOnly() {
        val b = body(
            condition = "小雨",
            metrics = AtmosphericMetrics(precipProbabilityPct = 80, cloudCoverPct = 65, visibilityKm = 8.2),
        )
        val s = processSummary(b)
        assertNotNull(s)
        s!!
        assertEquals("降水过程", s.title)
        assertEquals("小雨", s.headline)
        assertTrue(s.caption.contains("云量 65%"))
        assertTrue(s.caption.contains("能见度约 8.2 km") || s.caption.contains("能见度约"))
        assertFalse(s.caption.contains("80"))
        assertFalse(s.headline.contains("无降水"))
        assertFalse(s.caption.contains("无降水"))
        assertClean(s)
    }

    @Test
    fun earthLowPrecipProbabilityDoesNotClaimNoRainSoon() {
        val b = body(
            condition = "多云",
            metrics = AtmosphericMetrics(precipProbabilityPct = 10, cloudCoverPct = 40, visibilityKm = null),
        )
        val s = processSummary(b)!!
        assertEquals("多云", s.headline)
        assertFalse(s.headline.contains("短时间内无降水"))
        assertFalse(s.caption.contains("短时间内无降水"))
        assertFalse(s.caption.contains("10"))
        assertEquals("云量 40%", s.caption)
        assertClean(s)
    }

    @Test
    fun earthWithoutCloudAndVisibilityFallsBackToWindOrNeutralText() {
        val wind = WindInfo(4.2, WindUnit.MPS, directionDeg = 90)
        val withWind = processSummary(
            body(metrics = AtmosphericMetrics(precipProbabilityPct = 55), wind = wind),
        )!!
        assertEquals(wind.shortText(), withWind.caption)
        assertFalse(withWind.caption.contains("%"))

        val noWind = processSummary(body(metrics = AtmosphericMetrics(precipProbabilityPct = 55)))!!
        assertTrue(noWind.caption.isNotBlank())
        assertFalse(noWind.caption.contains("%"))
        assertFalse(noWind.caption.contains("55"))
        assertClean(withWind)
        assertClean(noWind)
    }

    @Test
    fun nonEarthBranchesKeepOriginalStructureAndIgnorePrecipProbability() {
        val dust = processSummary(
            body("mars_test", "mars", "尘暴", AtmosphericMetrics(visibilityKm = 2.0, precipProbabilityPct = 60)),
        )!!
        assertEquals("局地过程", dust.title)
        assertEquals("尘暴", dust.headline)
        assertTrue(dust.caption.contains("能见度约"))

        val cloud = processSummary(body("venus_test", "venus", "硫酸云"))!!
        assertEquals("云层过程", cloud.title)
        assertEquals("硫酸云覆盖", cloud.headline)

        val methane = processSummary(body("titan_test", "saturn", "甲烷雨"))!!
        assertEquals("局地过程", methane.title)
        assertEquals("甲烷雨", methane.headline)

        val wind = WindInfo(15.0, WindUnit.MPS)
        val strongWind = processSummary(body("exo_test", "exo", "强风", wind = wind))!!
        assertEquals("风场过程", strongWind.title)
        assertEquals(wind.shortText(), strongWind.caption)

        val storm = processSummary(body("neptune_058", "neptune", "大暗斑 风暴", wind = wind))!!
        assertEquals("风暴过程", storm.title)
        assertEquals(wind.shortText(), storm.caption)

        val volcano = processSummary(body("io_test", "jupiter", "火山羽流"))!!
        assertEquals("喷发过程", volcano.title)
        assertEquals("火山羽流", volcano.headline)

        for (s in listOf(dust, cloud, methane, strongWind, storm, volcano)) assertClean(s)
        assertNull(processSummary(body("mars_calm", "mars", "晴", AtmosphericMetrics(precipProbabilityPct = 70))))
        assertNull(processSummary(body("earth_calm", "earth", "晴", AtmosphericMetrics())))
    }
}
