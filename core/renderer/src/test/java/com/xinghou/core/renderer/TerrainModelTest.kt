package com.xinghou.core.renderer

import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.SceneQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerrainModelTest {

    @Test
    fun terrainModeForCoversRepresentativeScenes() {
        assertEquals(SceneGpuParams.TERRAIN_ALPINE, terrainModeFor(SceneKind.EARTH_NIGHT_CLOUD, 5200.0))
        assertEquals(SceneGpuParams.TERRAIN_GENERIC_RIDGE, terrainModeFor(SceneKind.EARTH_NIGHT_CLOUD, 120.0))
        assertEquals(SceneGpuParams.TERRAIN_MARS_DUNE, terrainModeFor(SceneKind.MARS_TWILIGHT, 0.0))
        assertEquals(SceneGpuParams.TERRAIN_AIRLESS_CRATER, terrainModeFor(SceneKind.MOON_NIGHT, 0.0))
        assertEquals(SceneGpuParams.TERRAIN_CLOUD_DECK, terrainModeFor(SceneKind.JUPITER_BANDS, 0.0))
        assertEquals(SceneGpuParams.TERRAIN_NONE, terrainModeFor(SceneKind.GALAXY, 0.0))
        assertEquals(SceneGpuParams.TERRAIN_GENERIC_RIDGE, terrainModeFor(SceneKind.VENUS_CLOUD, 0.0))
    }

    @Test
    fun terrainParamsAlpineAndAirless() {
        val alpine = terrainParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 5200.0)
        assertEquals(SceneGpuParams.TERRAIN_ALPINE, alpine.mode)
        assertEquals(0.60f, alpine.horizonY, 1e-6f)
        assertEquals(0.30f, alpine.parallax, 1e-6f)
        assertEquals(0.55f, alpine.snowLine, 1e-6f)
        assertEquals(1.0f, alpine.ridgeStrength, 1e-6f)

        val moon = terrainParamsFor(SceneKind.MOON_NIGHT, "晴", 0.0)
        assertEquals(SceneGpuParams.TERRAIN_AIRLESS_CRATER, moon.mode)
        assertEquals(0f, moon.snowLine, 1e-6f)
        assertTrue(moon.parallax > 0f)

        val calm = terrainParamsFor(SceneKind.JUPITER_BANDS, "氨云", 0.0)
        val storm = terrainParamsFor(SceneKind.JUPITER_BANDS, "强风 云层", 0.0)
        assertTrue(storm.ridgeStrength > calm.ridgeStrength)

        val none = terrainParamsFor(SceneKind.BLACK_HOLE, "活动", 0.0)
        assertEquals(SceneGpuParams.TERRAIN_NONE, none.mode)
        assertEquals(0f, none.ridgeStrength, 1e-6f)
    }

    @Test
    fun fogParamsDensityRespondsToSceneAndDust() {
        assertEquals(0f, fogParamsFor(SceneKind.GALAXY, "活动", 0f, 0.0).density, 1e-6f)
        val airless = fogParamsFor(SceneKind.MOON_NIGHT, "晴", 0f, 0.0)
        assertTrue(airless.density < 0.1f)
        val alpine = fogParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 0f, 5200.0)
        assertTrue(alpine.density > 0.3f)
        val marsCalm = fogParamsFor(SceneKind.MARS_TWILIGHT, "晴", 0f, 0.0)
        val marsDust = fogParamsFor(SceneKind.MARS_TWILIGHT, "尘暴", 1f, 0.0)
        assertTrue(marsDust.density > marsCalm.density)
        assertTrue(marsDust.mie > marsCalm.mie)
        assertTrue(marsDust.driftSpeed > marsCalm.driftSpeed)
        assertTrue(marsDust.density <= 1f && marsDust.density >= 0f)
    }

    @Test
    fun sceneGpuParamsDetailLayersFollowQuality() {
        val high = sceneGpuParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 5200.0, 0f, SceneQuality.HIGH)
        val medium = sceneGpuParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 5200.0, 0f, SceneQuality.MEDIUM)
        val low = sceneGpuParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 5200.0, 0f, SceneQuality.LOW)
        val stat = sceneGpuParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 5200.0, 0f, SceneQuality.STATIC)
        // 质量档只降分辨率：层数预算在各档位一致，避免切档构图/细节跳变
        assertEquals(com.xinghou.core.scene.VISUAL_LAYER_COUNT, high.detailLayers)
        assertEquals(high.detailLayers, medium.detailLayers)
        assertEquals(high.detailLayers, low.detailLayers)
        assertEquals(high.detailLayers, stat.detailLayers)
        assertEquals(SceneGpuParams.TERRAIN_ALPINE, high.terrain.mode)
    }
}
