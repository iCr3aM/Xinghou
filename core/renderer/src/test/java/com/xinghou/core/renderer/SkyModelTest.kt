package com.xinghou.core.renderer

import androidx.compose.ui.graphics.Color
import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.HeroPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyModelTest {

    private fun palette(dust: Float = 0f): HeroPalette = HeroPalette(
        top = Color(0xFF102030),
        mid = Color(0xFF405060),
        bottom = Color(0xFF708090),
        accentStart = Color.Red,
        accentMid = Color.Green,
        accentEnd = Color.Blue,
        dustLevel = dust,
        contentTop = Color.Black,
        contentMid = Color.Black,
        contentBottom = Color.Black,
        cardTint = Color.Black,
        cardStroke = Color.Black,
        divider = Color.Black,
        textSecondary = Color.Black,
    )

    @Test
    fun skyPeriodForClassifiesFourKeyframes() {
        assertEquals(SkyPeriod.NIGHT, skyPeriodFor(-30.0))
        assertEquals(SkyPeriod.NIGHT, skyPeriodFor(-12.0))
        assertEquals(SkyPeriod.TWILIGHT, skyPeriodFor(-11.9))
        assertEquals(SkyPeriod.TWILIGHT, skyPeriodFor(-0.1))
        assertEquals(SkyPeriod.GOLDEN, skyPeriodFor(0.0))
        assertEquals(SkyPeriod.GOLDEN, skyPeriodFor(11.9))
        assertEquals(SkyPeriod.DAY, skyPeriodFor(12.0))
        assertEquals(SkyPeriod.DAY, skyPeriodFor(45.0))
    }

    @Test
    fun skyDaylightAndTwilightStayWithinUnitRange() {
        assertEquals(0f, skyDaylightFor(-30.0), 1e-6f)
        assertEquals(0f, skyDaylightFor(-6.0), 1e-6f)
        assertEquals(0.5f, skyDaylightFor(0.0), 1e-6f)
        assertEquals(1f, skyDaylightFor(6.0), 1e-6f)
        assertEquals(1f, skyDaylightFor(40.0), 1e-6f)
        assertEquals(0f, skyTwilightFor(20.0), 1e-6f)
        assertTrue(skyTwilightFor(-2.0) > skyTwilightFor(-10.0))
        assertTrue(skyTwilightFor(0.0) > 0.5f)
    }

    @Test
    fun skyModeForMapsAtmosphereAirlessAndDeck() {
        assertEquals(SkyFramePalette.MODE_ATMOSPHERE, skyModeFor(SceneKind.EARTH_NIGHT_CLOUD))
        assertEquals(SkyFramePalette.MODE_ATMOSPHERE, skyModeFor(SceneKind.MARS_TWILIGHT))
        assertEquals(SkyFramePalette.MODE_AIRLESS, skyModeFor(SceneKind.MOON_NIGHT))
        assertEquals(SkyFramePalette.MODE_AIRLESS, skyModeFor(SceneKind.PLUTO_ICE))
        assertEquals(SkyFramePalette.MODE_DECK, skyModeFor(SceneKind.JUPITER_BANDS))
        assertEquals(SkyFramePalette.MODE_SUN, skyModeFor(SceneKind.SUN_PHOTOSPHERE))
        // D7 专属深空/深海模式（与 AGSL 同构图）
        assertEquals(SkyFramePalette.MODE_BLACK_HOLE, skyModeFor(SceneKind.BLACK_HOLE))
        assertEquals(SkyFramePalette.MODE_SUPERNOVA, skyModeFor(SceneKind.SUPERNOVA_REMNANT))
        assertEquals(SkyFramePalette.MODE_SUPERNOVA, skyModeFor(SceneKind.SUPERNOVA_PROGENITOR))
        assertEquals(SkyFramePalette.MODE_MAGNETAR, skyModeFor(SceneKind.MAGNETAR))
        assertEquals(SkyFramePalette.MODE_GALAXY, skyModeFor(SceneKind.GALAXY))
        assertEquals(SkyFramePalette.MODE_DEEP_SEA, skyModeFor(SceneKind.DEEP_SEA))
    }

    @Test
    fun skyFramePaletteDayAndNightSwapStarAndDaylight() {
        val day = skyFramePalette(SceneKind.EARTH_NIGHT_CLOUD, "晴", 35.0, 30.0, palette())
        val night = skyFramePalette(SceneKind.EARTH_NIGHT_CLOUD, "晴 夜间", -25.0, 30.0, palette())
        assertEquals(1f, day.daylight, 1e-6f)
        assertEquals(0f, day.starIntensity, 1e-6f)
        assertEquals(0f, day.night, 1e-6f)
        assertEquals(0f, night.daylight, 1e-6f)
        assertEquals(1f, night.night, 1e-6f)
        assertTrue(night.starIntensity > 0.5f)
        assertTrue(night.topArgb != day.topArgb)
        assertTrue(day.hazeDensity > 0f)
    }

    @Test
    fun skyFramePaletteTwilightWarmsHorizonAndAirlessKeepsStars() {
        val dusk = skyFramePalette(SceneKind.MARS_TWILIGHT, "高尘", -4.0, 0.0, palette(dust = 0.68f))
        assertEquals(SkyPeriod.TWILIGHT, skyPeriodFor(-4.0))
        assertTrue(dusk.twilight > 0.5f)
        assertEquals(0.68f, dusk.dust, 1e-6f)
        assertTrue(dusk.hazeDensity > 0.5f)

        val moonDay = skyFramePalette(SceneKind.MOON_NIGHT, "晴 无大气", 40.0, 0.0, palette())
        assertEquals(SkyFramePalette.MODE_AIRLESS, moonDay.mode)
        assertEquals(0.88f, moonDay.starIntensity, 1e-6f)
        assertEquals(0f, moonDay.hazeDensity, 1e-6f)

        val jupiter = skyFramePalette(SceneKind.JUPITER_BANDS, "氨云", 35.0, 0.0, palette())
        assertEquals(SkyFramePalette.MODE_DECK, jupiter.mode)
        assertEquals(0f, jupiter.hazeDensity, 1e-6f)
    }

    @Test
    fun marsNightElevationKeepsTwilightKeyframe() {
        val base = palette()
        val marsNight = skyFramePalette(SceneKind.MARS_TWILIGHT, "晴", -25.0, 0.0, base)
        val twilightKey = skyKeyframeFor(SkyPeriod.TWILIGHT, base, skySunColor(SceneKind.MARS_TWILIGHT))
        assertEquals(twilightKey.midArgb, marsNight.midArgb)
        assertEquals(SkyFramePalette.MODE_ATMOSPHERE, marsNight.mode)
        assertTrue(marsNight.starIntensity > 0.4f)
        val marsDusk = skyFramePalette(SceneKind.MARS_TWILIGHT, "晴", -4.0, 0.0, base)
        assertEquals(marsNight.midArgb, marsDusk.midArgb)
    }

    @Test
    fun earthNightSkyPaletteHasIndependentSafeMoonPosition() {
        val p = skyFramePalette(SceneKind.EARTH_NIGHT_CLOUD, "晴", 20.0, 0.0, palette())
        assertEquals(0.82f, p.moonX, 1e-6f)
        assertEquals(0.46f, p.moonY, 1e-6f)
        assertTrue(p.moonX != p.sunX || p.moonY != p.sunY)
        val moon = skyFramePalette(SceneKind.MOON_NIGHT, "晴", 20.0, 0.0, palette())
        assertEquals(moon.sunX, moon.moonX, 1e-6f)
        assertEquals(moon.sunY, moon.moonY, 1e-6f)
    }

    @Test
    fun skySunPositionAndColorMatchSceneComposition() {
        val (earthX, earthY) = skySunPosition(SceneKind.EARTH_NIGHT_CLOUD)
        assertEquals(0.78f, earthX, 1e-6f)
        assertEquals(0.16f, earthY, 1e-6f)
        assertEquals(0xFFF4C98E.toInt(), skySunColor(SceneKind.MARS_TWILIGHT))
        assertEquals(0xFFFFF5E0.toInt(), skySunColor(SceneKind.MOON_NIGHT))
    }

    @Test
    fun skyKeyframeNightDarkensAndTwilightWarmsBasePalette() {
        val base = palette()
        val night = skyKeyframeFor(SkyPeriod.NIGHT, base, 0xFFF4F7FF.toInt())
        val day = skyKeyframeFor(SkyPeriod.DAY, base, 0xFFF4F7FF.toInt())
        val twilight = skyKeyframeFor(SkyPeriod.TWILIGHT, base, 0xFFF4F7FF.toInt())
        assertTrue(redOf(night.topArgb) < redOf(day.topArgb))
        assertTrue(night.starIntensity > day.starIntensity)
        assertTrue(twilight.horizonGlow > day.horizonGlow)
        assertTrue(redOf(twilight.midArgb) > redOf(day.midArgb))
        assertTrue(blueOf(twilight.midArgb) < blueOf(day.midArgb))
    }

    @Test
    fun mixAndScaleArgbClampAndInterpolate() {
        assertEquals(0xFF000000.toInt(), scaleArgb(0xFFFFFFFF.toInt(), 0f))
        assertEquals(0xFFFFFFFF.toInt(), scaleArgb(0xFFFFFFFF.toInt(), 1f))
        assertEquals(0xFF808080.toInt(), mixArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f))
        assertEquals(0xFF000000.toInt(), mixArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), -1f))
        assertEquals(0xFFFFFFFF.toInt(), mixArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 2f))
    }

    @Test
    fun skyFramePaletteThemeOverridesMatchResolver() {
        val base = palette()
        val default = skyFramePalette(SceneKind.EARTH_NIGHT_CLOUD, "晴", 35.0, 30.0, base)
        val forced = skyFramePalette(
            SceneKind.EARTH_NIGHT_CLOUD, "晴", 35.0, 30.0, base,
            daylightOverride = 0.25f,
            twilightOverride = 0.8f,
            dustOverride = 0.4f,
        )
        assertEquals(0.25f, forced.daylight, 1e-6f)
        assertEquals(0.75f, forced.night, 1e-6f)
        assertEquals(0.4f, forced.dust, 1e-6f)
        assertTrue(forced.twilight > 0f)
        assertTrue(forced.hazeDensity > default.hazeDensity)
    }

    private fun redOf(argb: Int): Int = (argb shr 16) and 0xFF
    private fun blueOf(argb: Int): Int = argb and 0xFF
}
