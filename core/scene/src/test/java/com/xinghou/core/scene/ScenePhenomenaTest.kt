package com.xinghou.core.scene

import com.xinghou.core.model.SceneKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenePhenomenaTest {

    @Test
    fun marsSunsetTurnsBlueNearHorizon() {
        val day = scenePhenomenaFor(SceneKind.MARS_TWILIGHT, "晴", 35.0)
        val dusk = scenePhenomenaFor(SceneKind.MARS_TWILIGHT, "晴", -4.0)
        assertEquals(0f, day.blueSunset, 1e-6f)
        assertTrue(dusk.blueSunset > 0.5f)
    }

    @Test
    fun weatherConditionsMapToBodySpecificPhenomena() {
        assertTrue(scenePhenomenaFor(SceneKind.TITAN, "甲烷雨", 10.0).methaneRain > 0.5f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.TITAN, "晴", 10.0).methaneRain, 1e-6f)
        assertEquals(3, scenePhenomenaFor(SceneKind.TITAN, "晴", 10.0).hazeLayers)

        assertTrue(scenePhenomenaFor(SceneKind.EXO_HOT_JUPITER, "铁雨", 10.0).ironRain > 0.5f)
        assertTrue(scenePhenomenaFor(SceneKind.HOT_JUPITER, "铁雨 雷", 10.0).lightning > 0.5f)
        assertTrue(scenePhenomenaFor(SceneKind.LAVA_PLANET, "岩雨", 10.0).rockRain > 0.5f)

        assertEquals(1f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "雷阵雨", 10.0).lightning, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "雷阵雨", 10.0).raindrop, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "小雪", 10.0).frost, 1e-6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 10.0).frost, 1e-6f)
        // 闪电必须有真实雷暴条件；普通铁雨不再常驻闪电（老实现为 0.8 常亮）
        assertEquals(0f, scenePhenomenaFor(SceneKind.HOT_JUPITER, "铁雨", 10.0).lightning, 1e-6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.EXO_HOT_JUPITER, "铁雨", 10.0).lightning, 1e-6f)
        val venus = scenePhenomenaFor(SceneKind.VENUS_CLOUD, "硫酸云", 10.0)
        assertEquals(0f, venus.lightning, 1e-6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.VENUS_CLOUD, "硫酸云 超旋", 10.0).lightning, 1e-6f)
    }

    @Test
    fun snowHeavinessFrontCloudAndLightningAreScoped() {
        assertEquals(1f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "暴雪", 10.0).snowHeaviness, 1e-6f)
        assertEquals(0.25f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "小雪", 10.0).snowHeaviness, 1e-6f)
        assertTrue(scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "降雪", 10.0).snowHeaviness in 0.4f..0.8f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 10.0).snowHeaviness, 1e-6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 10.0).foregroundCloud, 1e-6f)
        assertTrue(scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", 10.0).foregroundCloud in 0.2f..0.5f)
        assertTrue(scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "阴", 10.0).foregroundCloud > 0.45f)
        assertTrue(scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "降雪", 10.0).foregroundCloud > 0.6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.MOON_NIGHT, "晴", 10.0).foregroundCloud, 1e-6f)
    }

    @Test
    fun bodySignaturePhenomenaAreSetOnlyForMatchingKinds() {
        val venus = scenePhenomenaFor(SceneKind.VENUS_CLOUD, "硫酸云", 10.0)
        assertEquals(1f, venus.sulfuric, 1e-6f)
        assertEquals(2, venus.hazeLayers)
        assertEquals(1f, scenePhenomenaFor(SceneKind.SATURN_RINGS, "晴", 10.0).ring, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.IO, "晴", 10.0).plume, 1e-6f)
        val enceladus = scenePhenomenaFor(SceneKind.ENCELADUS, "晴", 10.0)
        assertEquals(1f, enceladus.geyser, 1e-6f)
        assertEquals(1f, enceladus.icePlain, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.PLUTO_ICE, "晴", 10.0).icePlain, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.JUPITER_BANDS, "晴", 10.0).vortex, 1e-6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.MOON_NIGHT, "晴", 10.0).ring, 1e-6f)
    }

    @Test
    fun rainHeavinessAndCryoFrostCoverNewClimateConditions() {
        assertEquals(0.25f, rainHeavinessFor("小雨"), 1e-6f)
        assertEquals(0.55f, rainHeavinessFor("中雨"), 1e-6f)
        assertEquals(1f, rainHeavinessFor("大雨"), 1e-6f)
        assertEquals(0.85f, rainHeavinessFor("雷阵雨"), 1e-6f)
        assertEquals(0f, rainHeavinessFor("晴"), 1e-6f)
        assertEquals(0.25f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "小雨", 10.0).rainHeaviness, 1e-6f)
        assertEquals(0.55f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "中雨", 10.0).rainHeaviness, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.EARTH_NIGHT_CLOUD, "大雨", 10.0).rainHeaviness, 1e-6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.MARS_TWILIGHT, "大雨", 10.0).rainHeaviness, 1e-6f)

        assertEquals(1f, scenePhenomenaFor(SceneKind.MARS_TWILIGHT, "CO₂ 霜", 10.0).frost, 1e-6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.MARS_TWILIGHT, "水冰云", 10.0).frost, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.PLUTO_ICE, "极寒", 10.0).frost, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.IO, "SO₂ 霜", 10.0).frost, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.ENCELADUS, "冰喷泉 减弱", 10.0).frost, 1e-6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.MOON_NIGHT, "晴", 10.0).frost, 1e-6f)

        assertEquals(0.35f, scenePhenomenaFor(SceneKind.VENUS_CLOUD, "硫酸云 云内放电", 10.0).lightning, 1e-6f)
        assertEquals(1.35f, scenePhenomenaFor(SceneKind.VENUS_CLOUD, "硫酸云 超旋", 10.0).venusSuperRotation, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.VENUS_CLOUD, "硫酸云", 10.0).venusSuperRotation, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.JUPITER_BANDS, "氨云 雷暴", 10.0).lightning, 1e-6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.JUPITER_BANDS, "大红斑 风暴", 10.0).lightning, 1e-6f)
        assertEquals(0f, scenePhenomenaFor(SceneKind.JUPITER_BANDS, "极区 风暴", 10.0).lightning, 1e-6f)

        val glass = scenePhenomenaFor(SceneKind.EXO_HOT_JUPITER, "玻璃雨", 10.0)
        assertEquals(1f, glass.glassRain, 1e-6f)
        assertEquals(0f, glass.ironRain, 1e-6f)
        val iron = scenePhenomenaFor(SceneKind.EXO_HOT_JUPITER, "铁雨", 10.0)
        assertEquals(1f, iron.ironRain, 1e-6f)
        assertEquals(0f, iron.glassRain, 1e-6f)
        val rock = scenePhenomenaFor(SceneKind.LAVA_PLANET, "岩雨", 10.0)
        assertEquals(1f, rock.rockRain, 1e-6f)
        assertEquals(0f, rock.glassRain, 1e-6f)
    }

    @Test
    fun advancedWeatherAndDeepSpaceParametersAreBodyScoped() {
        assertTrue(scenePhenomenaFor(SceneKind.MARS_TWILIGHT, "尘暴", 10.0).dustGrading > 0.9f)
        assertTrue(scenePhenomenaFor(SceneKind.MARS_TWILIGHT, "晴", 10.0).dustGrading < 0.5f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.VENUS_CLOUD, "硫酸云", 10.0).venusSuperRotation, 1e-6f)
        assertTrue(scenePhenomenaFor(SceneKind.MERCURY_SOLAR, "晴", 10.0).mercurySodiumTail > 0.3f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.SATURN_RINGS, "晴", 10.0).saturnRingGap, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.PLUTO_ICE, "晴", 10.0).plutoHeart, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.SUN_PHOTOSPHERE, "耀斑", 10.0).solarActivity, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.BLACK_HOLE, "活动", 10.0).blackHoleBeaming, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.SUPERNOVA_REMNANT, "活动", 10.0).supernovaFilaments, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.MAGNETAR, "活动", 10.0).magnetarArcs, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.GALAXY, "晴", 10.0).galaxyArms, 1e-6f)
        assertEquals(1f, scenePhenomenaFor(SceneKind.DEEP_SEA, "暗流", 10.0).deepSeaSnow, 1e-6f)
        // 金星只有硫酸云，不映射任何降雨/雨滴粒子
        val venus = scenePhenomenaFor(SceneKind.VENUS_CLOUD, "硫酸云", 10.0)
        assertEquals(0f, venus.raindrop, 1e-6f)
        assertEquals(0f, venus.methaneRain, 1e-6f)
        assertEquals(0f, venus.ironRain, 1e-6f)
    }
}
