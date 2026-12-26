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
}
