package com.xinghou.core.domain.theme

import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ClimateSpec
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneThemeResolverTest {

    private fun body(kind: SceneKind, accent: Long = 0xFFF2A05C, condition: String = "晴 无大气"): CelestialBody =
        CelestialBody(
            id = "test",
            nameZh = "测试",
            nameEn = "Test",
            bodyType = BodyType.PLANET,
            landable = true,
            primaryMetricLabel = "地表温度",
            temperatureKind = TemperatureKind.SURFACE,
            locationName = "测试",
            condition = condition,
            temperatureC = 0,
            highC = 10,
            lowC = -10,
            environmentPill = EnvironmentPill("无风", PillKind.WIND),
            scene = SceneSpec(
                kind = kind,
                topColor = 0xFF102030,
                midColor = 0xFF203040,
                bottomColor = 0xFF080A0F,
                contentTopColor = 0xFF101010,
                contentBottomColor = 0xFF080808,
                accentStartColor = accent,
                accentMidColor = accent,
                accentEndColor = accent,
            ),
            forecast = emptyList(),
            hourly = emptyList(),
            details = emptyList(),
            advice = emptyList(),
            climateSpec = ClimateSpec(model = com.xinghou.core.model.ClimateModelKind.MOON, elevationM = 1234.0),
            solarElevationDeg = 30.0,
        )

    @Test
    fun `resolves sky accent and surface tint deterministically`() {
        val spec = SceneThemeResolver.resolve(body(SceneKind.MOON_NIGHT))
        assertEquals(0xFF102030L, spec.skyTopArgb)
        assertTrue(spec.isAirless)
        assertEquals(1234f, spec.sceneParams["elevationM"])
        assertTrue((spec.surfaceTintArgb ushr 24) == 0xFFL)
    }

    @Test
    fun `daylight factor interpolates between night and day`() {
        assertEquals(0f, SceneThemeResolver.computeDaylight(-30.0), 0.001f)
        assertEquals(1f, SceneThemeResolver.computeDaylight(30.0), 0.001f)
        assertTrue(SceneThemeResolver.computeDaylight(0.0) in 0.45f..0.55f)
        assertTrue(SceneThemeResolver.computeTwilight(0.0) > 0.3f)
        assertFalse(SceneThemeResolver.isAirless(body(SceneKind.EARTH_NIGHT_CLOUD)))
    }

    @Test
    fun `dust condition raises dust level`() {
        val spec = SceneThemeResolver.resolve(body(SceneKind.MARS_TWILIGHT, condition = "尘暴"))
        assertEquals(1.0f, spec.dustLevel, 0.001f)
    }
}
