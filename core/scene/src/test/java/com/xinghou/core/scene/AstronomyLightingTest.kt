package com.xinghou.core.scene

import com.xinghou.core.model.SceneKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class AstronomyLightingTest {

    @Test
    fun earthSunPositionFollowsAzimuthAndElevation() {
        val noon = AstronomyLighting.sunLighting(SceneKind.EARTH_NIGHT_CLOUD, 70.0, 180.0)
        val dawn = AstronomyLighting.sunLighting(SceneKind.EARTH_NIGHT_CLOUD, 5.0, 90.0)
        val dusk = AstronomyLighting.sunLighting(SceneKind.EARTH_NIGHT_CLOUD, 5.0, 270.0)
        val lowSun = AstronomyLighting.sunLighting(SceneKind.EARTH_NIGHT_CLOUD, 10.0, 180.0)

        // 正午太阳在画面中线且高于低角度太阳
        assertEquals(0.5f, noon.screenX, 1e-4f)
        assertTrue(noon.screenY < lowSun.screenY)
        // 东侧（90°）在左，西侧（270°）在右，且关于中线对称
        assertTrue(dawn.screenX < 0.5f)
        assertTrue(dusk.screenX > 0.5f)
        assertEquals(1f, dawn.screenX + dusk.screenX, 1e-4f)
        // 高太阳 → 曝光更高
        assertTrue(noon.exposure > dawn.exposure)
        assertTrue(noon.ambient > dawn.ambient)
    }

    @Test
    fun lightDirectionIsNormalizedAndMatchesSunSide() {
        val east = AstronomyLighting.sunLighting(SceneKind.EARTH_NIGHT_CLOUD, 30.0, 90.0)
        val west = AstronomyLighting.sunLighting(SceneKind.EARTH_NIGHT_CLOUD, 30.0, 270.0)
        for (l in listOf(east, west)) {
            val len = sqrt(l.dirX * l.dirX + l.dirY * l.dirY + l.dirZ * l.dirZ)
            assertEquals(1f, len, 1e-4f)
            assertTrue(l.dirZ > 0f)
            assertTrue(l.dirY < 0f)
            // 光照方向 x 与屏幕太阳侧别一致
            assertEquals(kotlin.math.sign(l.screenX - 0.5f), kotlin.math.sign(l.dirX))
        }
        assertTrue(east.dirX < 0f && west.dirX > 0f)
        val night = AstronomyLighting.sunLighting(SceneKind.EARTH_NIGHT_CLOUD, -20.0, 180.0)
        assertEquals(0f, night.daylight, 1e-6f)
        assertTrue(night.exposure < east.exposure)
    }

    @Test
    fun otherBodiesKeepCompositionBaselineAndShiftWithElevation() {
        for (kind in SceneKind.entries) {
            if (kind == SceneKind.EARTH_NIGHT_CLOUD) continue
            val (bx, by) = AstronomyLighting.defaultSunPos(kind)
            val l = AstronomyLighting.sunLighting(kind, 35.0, 180.0)
            assertEquals(bx, l.screenX, 1e-6f)
            assertEquals(by.coerceIn(0.04f, 0.94f), l.screenY, 1e-6f)
        }
        val low = AstronomyLighting.sunLighting(SceneKind.MARS_TWILIGHT, -10.0, 180.0)
        val high = AstronomyLighting.sunLighting(SceneKind.MARS_TWILIGHT, 60.0, 180.0)
        assertTrue(low.screenY > high.screenY)
        assertTrue(high.exposure > low.exposure)
    }

    @Test
    fun bodyRotationCoversSolarSystemReferences() {
        val mars = AstronomyLighting.bodyRotation(SceneKind.MARS_TWILIGHT)
        assertEquals(24.6597, mars.solarDayHours, 1e-4)
        assertEquals(25.19, mars.axialTiltDeg, 1e-4)
        val jupiter = AstronomyLighting.bodyRotation(SceneKind.JUPITER_BANDS)
        assertEquals(9.925, jupiter.siderealRotationHours, 1e-4)
        val venus = AstronomyLighting.bodyRotation(SceneKind.VENUS_CLOUD)
        assertTrue(venus.retrograde)
        assertEquals(177.4, venus.axialTiltDeg, 1e-4)
        assertTrue(AstronomyLighting.bodyRotation(SceneKind.URANUS_BANDS).retrograde)
        assertTrue(AstronomyLighting.bodyRotation(SceneKind.PLUTO_ICE).retrograde)
        val titan = AstronomyLighting.bodyRotation(SceneKind.TITAN)
        assertEquals(15.95, titan.solarDayHours / 24.0, 0.01)
        val io = AstronomyLighting.bodyRotation(SceneKind.IO)
        assertEquals(1.769, io.solarDayHours / 24.0, 0.01)
    }

    @Test
    fun rotationPhaseAdvancesAndStaysInUnitRange() {
        val hour = 3_600_000L
        for (kind in listOf(SceneKind.JUPITER_BANDS, SceneKind.VENUS_CLOUD, SceneKind.MARS_TWILIGHT)) {
            val a = AstronomyLighting.rotationPhase(kind, 1_700_000_000_000L)
            val b = AstronomyLighting.rotationPhase(kind, 1_700_000_000_000L + hour)
            assertTrue("phase range ${kind.name}", a in 0f..1f && b in 0f..1f)
            assertNotEquals("phase advances ${kind.name}", a, b)
        }
        // 木星 9.925h 自转：1 小时后相位前进约 0.1008
        val p0 = AstronomyLighting.rotationPhase(SceneKind.JUPITER_BANDS, 0L)
        val p1 = AstronomyLighting.rotationPhase(SceneKind.JUPITER_BANDS, hour)
        assertEquals((1.0 / 9.925).toFloat(), (p1 - p0 + 1f) % 1f, 1e-4f)
    }

    @Test
    fun moonPhaseAndEarthshineVaryWithDate() {
        val day = 86_400_000L
        val base = 1_767_225_600_000L // 2026-01-01T00:00:00Z
        val phases = (0..14).map { MoonPhasePolicy.phaseFor(base + it * day) }
        assertTrue("moon phase changes across dates", phases.distinct().size > 10)
        for (p in phases) assertTrue(p in 0f..1f)
        val newMoon = MoonPhasePolicy.earthshine(0f)
        val fullMoon = MoonPhasePolicy.earthshine(0.5f)
        assertTrue(newMoon > fullMoon)
        assertTrue(abs(MoonPhasePolicy.illumination(0f)) < 1e-4f)
        assertEquals(1f, MoonPhasePolicy.illumination(0.5f), 1e-4f)
    }
}
