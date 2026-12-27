package com.xinghou.core.weatherscene

import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.scene.heroPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WeatherSceneModelTest {

    private fun body(
        id: String = "earth-beijing",
        kind: SceneKind = SceneKind.EARTH_NIGHT_CLOUD,
        condition: String = "小雨",
        elevationDeg: Double = 35.0,
        elevationM: Double = 50.0,
    ): CelestialBody = CelestialBody(
        id = id,
        parentBodyId = "earth",
        parentNameZh = "地球",
        nameZh = "北京",
        nameEn = "Beijing",
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "气温 20°C",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = "华北",
        condition = condition,
        temperatureC = 20,
        highC = 24,
        lowC = 16,
        environmentPill = EnvironmentPill("", PillKind.TEMPERATURE),
        scene = SceneSpec(
            kind = kind,
            topColor = 0xFF131B38,
            midColor = 0xFF283A62,
            bottomColor = 0xFF18223E,
            contentTopColor = 0xFF10172C,
            contentBottomColor = 0xFF0A0E1C,
            accentStartColor = 0xFF6EA8FF,
            accentMidColor = 0xFF6EA8FF,
            accentEndColor = 0xFF6EA8FF,
        ),
        forecast = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        solarElevationDeg = elevationDeg,
        solarAzimuthDeg = 180.0,
        climateSpec = com.xinghou.core.model.ClimateSpec(
            model = com.xinghou.core.model.ClimateModelKind.EARTH,
            elevationM = elevationM,
        ),
        wind = null,
    )

    @Test
    fun presetMappingCoversCoreWeather() {
        val day = 0.9f
        assertEquals(WeatherPreset.THUNDER, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "雷阵雨", day, 0f))
        assertEquals(WeatherPreset.RAIN_HEAVY, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "大雨", day, 0f))
        assertEquals(WeatherPreset.RAIN_MID, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "中雨", day, 0f))
        assertEquals(WeatherPreset.RAIN_LIGHT, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "小雨", day, 0f))
        assertEquals(WeatherPreset.BLIZZARD, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "暴雪", day, 0f))
        assertEquals(WeatherPreset.SNOW_HEAVY, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "大雪", day, 0f))
        assertEquals(WeatherPreset.SNOW_MID, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "中雪", day, 0f))
        assertEquals(WeatherPreset.SNOW_LIGHT, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "小雪", day, 0f))
        assertEquals(WeatherPreset.OVERCAST, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "阴", day, 0f))
        assertEquals(WeatherPreset.CLOUDY, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", day, 0f))
        assertEquals(WeatherPreset.FOG, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "雾", day, 0f))
        assertEquals(WeatherPreset.HAZE, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "霾", day, 0f))
        assertEquals(WeatherPreset.CLEAR_NIGHT, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 0.05f, 0f))
        assertEquals(WeatherPreset.CLEAR_DAY, WeatherSceneAdapter.presetFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 0.9f, 0f))
    }

    @Test
    fun keyframeSamplingIsDeterministicAndContinuous() {
        val kf = WeatherPresets.keyframesFor(WeatherPreset.CLEAR_DAY)
        val night = kf.sample(0f, 0f)
        val day = kf.sample(1f, 0f)
        val twilight = kf.sample(0.5f, 1f)
        assertEquals(0.55f, night.cloudAlphaMul, 1e-4f)
        assertEquals(1f, day.cloudAlphaMul, 1e-4f)
        assertEquals(0f, day.tintAlpha, 1e-4f)
        assertTrue(twilight.tintAlpha > day.tintAlpha)
        assertEquals(kf.sample(0.5f, 1f), WeatherPresets.keyframesFor(WeatherPreset.CLEAR_DAY).sample(0.5f, 1f))
        // 连续变化：相邻 daylight 采样差值有界
        val a = kf.sample(0.4f, 0f)
        val b = kf.sample(0.41f, 0f)
        assertTrue(kotlin.math.abs(a.exposure - b.exposure) < 0.01f)
    }

    @Test
    fun cloudLayoutsDeterministicAndTierSubset() {
        val first = WeatherPresets.cloudLayoutsFor(WeatherPreset.SNOW_HEAVY, "everest")
        val second = WeatherPresets.cloudLayoutsFor(WeatherPreset.SNOW_HEAVY, "everest")
        assertEquals(first, second)
        assertTrue(first.size in WeatherPreset.SNOW_HEAVY.minClouds..WeatherPreset.SNOW_HEAVY.maxClouds)
        assertNotEquals(first, WeatherPresets.cloudLayoutsFor(WeatherPreset.SNOW_HEAVY, "south-pole"))
        val high = WeatherPresets.selectCloudLayers(first, QualityTier.HIGH.maxCloudLayers)
        val low = WeatherPresets.selectCloudLayers(first, QualityTier.LOW.maxCloudLayers)
        assertTrue(low.size <= QualityTier.LOW.maxCloudLayers)
        assertTrue(low.all { layer -> high.any { it == layer || it.copy(alpha = layer.alpha) == layer.copy(alpha = it.alpha) && it.spriteIndex == layer.spriteIndex && it.x == layer.x } })
        assertTrue(WeatherPresets.selectCloudLayers(first, 0).isEmpty())
        assertTrue(WeatherPresets.cloudLayoutsFor(WeatherPreset.CLEAR_NIGHT, "any").isEmpty())
    }

    @Test
    fun framePlanIsDeterministicAndTierOnlyAffectsBudget() {
        val b = body(condition = "暴雪", elevationDeg = -5.0)
        val palette = heroPalette(b)
        val spec = WeatherSceneAdapter.from(b, palette, epochMillis = 1_700_000_000_000L)
        val highA = FramePlanner.plan(spec, QualityTier.HIGH)
        val highB = FramePlanner.plan(WeatherSceneAdapter.from(b, palette, epochMillis = 1_700_000_000_000L), QualityTier.HIGH)
        assertEquals(highA, highB)
        val low = FramePlanner.plan(spec, QualityTier.LOW)
        val lite = FramePlanner.plan(spec, QualityTier.LITE)
        val stat = FramePlanner.plan(spec, QualityTier.STATIC)
        assertEquals(highA.topArgb, low.topArgb)
        assertEquals(highA.preset, low.preset)
        assertEquals(WeatherPreset.BLIZZARD, highA.preset)
        assertEquals(PrecipKind.SNOW, highA.precip.kind)
        assertEquals(5, highA.precip.layers)
        assertEquals(3, low.precip.layers)
        assertEquals(2, lite.precip.layers)
        assertEquals(0, stat.precip.layers)
        assertTrue(highA.cloudLayers.size >= low.cloudLayers.size)
        assertTrue(low.cloudLayers.size <= QualityTier.LOW.maxCloudLayers)
        assertTrue(lite.cloudLayers.size <= QualityTier.LITE.maxCloudLayers)
        assertTrue(stat.cloudLayers.isEmpty())
        assertTrue(highA.cloudLayers.all { it.alpha in 0f..1f })
        assertFalse(highA.showLightning())
    }

    @Test
    fun adapterCoversAllSceneKindsWithoutCrash() {
        val kinds = SceneKind.values()
        for (kind in kinds) {
            val b = body(id = "body-$kind", kind = kind, condition = "多云", elevationDeg = 20.0)
            val spec = WeatherSceneAdapter.from(b, heroPalette(b), epochMillis = 1_700_000_000_000L)
            val plan = FramePlanner.plan(spec, QualityTier.HIGH)
            assertNotNull(plan)
            assertTrue(plan.exposure in 0.55f..1.25f)
            assertTrue(plan.daylight in 0f..1f)
            for (layer in plan.cloudLayers) {
                assertTrue(layer.spriteIndex in 0 until WeatherPresets.CLOUD_SPRITE_COUNT)
                assertTrue(layer.alpha in 0f..1f)
            }
        }
    }

    @Test
    fun deviceTierSelectorCoversLevels() {
        assertEquals(
            QualityTier.HIGH,
            DeviceTierSelector.select(DeviceCapabilities(false, 256, DeviceCapabilities.GLES_3_0, 35, 8)),
        )
        assertEquals(
            QualityTier.MEDIUM,
            DeviceTierSelector.select(DeviceCapabilities(false, 160, DeviceCapabilities.GLES_3_0, 33, 8)),
        )
        assertEquals(
            QualityTier.LOW,
            DeviceTierSelector.select(DeviceCapabilities(true, 128, DeviceCapabilities.GLES_3_0, 31, 4)),
        )
        assertEquals(
            QualityTier.LITE,
            DeviceTierSelector.select(DeviceCapabilities(true, 64, DeviceCapabilities.GLES_3_0, 29, 4)),
        )
        assertEquals(
            QualityTier.STATIC,
            DeviceTierSelector.select(DeviceCapabilities(false, 256, DeviceCapabilities.GLES_2_0, 35, 8)),
        )
        assertEquals(
            QualityTier.STATIC,
            DeviceTierSelector.select(DeviceCapabilities(false, 256, 0, 35, 8)),
        )
    }

    @Test
    fun sessionStateMachineKeepsSessionAcrossScrollAndSurfaceChanges() {
        val sm = SceneSessionStateMachine()
        assertEquals(SceneSessionState.IDLE, sm.state)
        sm.transition(SceneSessionEvent.ATTACH)
        assertEquals(SceneSessionState.STARTING, sm.state)
        sm.transition(SceneSessionEvent.SURFACE_READY)
        assertEquals(SceneSessionState.RUNNING, sm.state)
        assertTrue(sm.shouldSchedule())
        sm.transition(SceneSessionEvent.VISIBILITY_HIDDEN)
        assertEquals(SceneSessionState.OFFSCREEN, sm.state)
        assertFalse(sm.shouldSchedule())
        sm.transition(SceneSessionEvent.VISIBILITY_VISIBLE)
        assertEquals(SceneSessionState.RUNNING, sm.state)
        sm.transition(SceneSessionEvent.SURFACE_LOST)
        assertEquals(SceneSessionState.SURFACE_LOST, sm.state)
        sm.transition(SceneSessionEvent.SURFACE_READY)
        assertEquals(SceneSessionState.RUNNING, sm.state)
        sm.transition(SceneSessionEvent.APP_PAUSED)
        assertEquals(SceneSessionState.PAUSED, sm.state)
        sm.transition(SceneSessionEvent.APP_RESUMED)
        assertEquals(SceneSessionState.RUNNING, sm.state)
        sm.transition(SceneSessionEvent.RELEASE)
        assertEquals(SceneSessionState.STOPPED, sm.state)
        sm.transition(SceneSessionEvent.ATTACH)
        assertEquals(SceneSessionState.STOPPED, sm.state)
    }

    @Test
    fun assetsManifestMatchesModuleDirectory() {
        val moduleDir = System.getProperty("xinghou.module.dir")
        assertNotNull(moduleDir)
        val dir = File(moduleDir!!, "src/main/assets/weatherscene")
        assertTrue(File(dir, "assets_manifest.json").isFile)
        for (name in listOf("cloud_bank.png", "snow_puff.png", "rain_streak.png", "noise_lut.png", "overlay_clear.png", "overlay_overcast.png", "overlay_snow.png", "overlay_thunder.png")) {
            val file = File(dir, name)
            assertTrue("missing $name", file.isFile && file.length() > 1000)
        }
    }

    private fun FramePlan.showLightning(): Boolean = lightningEnabled
}
