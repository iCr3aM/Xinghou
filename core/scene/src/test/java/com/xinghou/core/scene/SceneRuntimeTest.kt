package com.xinghou.core.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneRuntimeTest {

    @Test
    fun legacyApiRoutesToRealisticFallbackInsteadOfStatic() {
        val selector = SceneQualitySelector(isLowRam = false, sdkInt = 30)
        assertEquals(SceneQuality.MEDIUM, selector.initialQuality())
        assertEquals(
            ScenePath.FALLBACK_PLATE,
            resolveScenePath(SceneQuality.MEDIUM, sdkInt = 30, agslReady = false, hasPlate = true),
        )
        assertEquals(
            ScenePath.FALLBACK_SOFT,
            resolveScenePath(SceneQuality.MEDIUM, sdkInt = 30, agslReady = false, hasPlate = false),
        )
    }

    @Test
    fun legacyApiLowRamStartsAtLowInsteadOfStatic() {
        assertEquals(SceneQuality.LOW, SceneQualitySelector(isLowRam = true, sdkInt = 26).initialQuality())
        assertEquals(SceneQuality.LOW, SceneQualitySelector(isLowRam = true, sdkInt = 32).initialQuality())
    }

    @Test
    fun modernDeviceStartsHighUnlessLowRam() {
        assertEquals(SceneQuality.HIGH, SceneQualitySelector(isLowRam = false, sdkInt = 33).initialQuality())
        assertEquals(SceneQuality.HIGH, SceneQualitySelector(isLowRam = false, sdkInt = 35).initialQuality())
        assertEquals(SceneQuality.LOW, SceneQualitySelector(isLowRam = true, sdkInt = 35).initialQuality())
    }

    @Test
    fun staticAlwaysRoutesToStaticFrameEvenWithAgs() {
        assertEquals(
            ScenePath.STATIC_PLATE,
            resolveScenePath(SceneQuality.STATIC, sdkInt = 35, agslReady = true, hasPlate = true),
        )
        assertEquals(
            ScenePath.STATIC_SOFT,
            resolveScenePath(SceneQuality.STATIC, sdkInt = 35, agslReady = true, hasPlate = false),
        )
    }

    @Test
    fun agsOnlyWhenApi33AndShaderReady() {
        assertEquals(
            ScenePath.AGSL,
            resolveScenePath(SceneQuality.HIGH, sdkInt = 33, agslReady = true, hasPlate = true),
        )
        assertEquals(
            ScenePath.FALLBACK_PLATE,
            resolveScenePath(SceneQuality.HIGH, sdkInt = 33, agslReady = false, hasPlate = true),
        )
        assertEquals(
            ScenePath.FALLBACK_SOFT,
            resolveScenePath(SceneQuality.MEDIUM, sdkInt = 32, agslReady = true, hasPlate = false),
        )
    }

    @Test
    fun tiersAreMonotonicAndStaticHasNoRenderBudget() {
        val high = SceneQuality.HIGH.tier()
        val medium = SceneQuality.MEDIUM.tier()
        val low = SceneQuality.LOW.tier()
        val static = SceneQuality.STATIC.tier()

        assertTrue(high.animate && medium.animate && low.animate)
        assertFalse(static.animate)

        assertEquals(1f, high.resolutionScale)
        assertTrue(high.resolutionScale > medium.resolutionScale)
        assertTrue(medium.resolutionScale > low.resolutionScale)
        assertTrue(low.resolutionScale > static.resolutionScale)
        assertEquals(0f, static.resolutionScale)

        assertEquals(5, high.cloudSteps)
        assertEquals(3, medium.cloudSteps)
        assertEquals(2, low.cloudSteps)
        assertEquals(0, static.cloudSteps)
        assertTrue(high.cloudSteps > medium.cloudSteps && medium.cloudSteps > low.cloudSteps && low.cloudSteps > static.cloudSteps)

        assertEquals(3, high.layerCount)
        assertEquals(2, medium.layerCount)
        assertEquals(1, low.layerCount)
        assertEquals(0, static.layerCount)
        assertTrue(high.layerCount > medium.layerCount && medium.layerCount > low.layerCount && low.layerCount > static.layerCount)
    }

    @Test
    fun hysteresisRequiresOneSecondBeforeDowngrade() {
        val selector = SceneQualitySelector(isLowRam = false, sdkInt = 35)
        var quality = SceneQuality.HIGH
        quality = selector.onFrame(quality, frameMs = 50L)
        assertEquals(SceneQuality.HIGH, quality)
        repeat(19) { quality = selector.onFrame(quality, frameMs = 50L) }
        assertEquals(SceneQuality.MEDIUM, quality)
        repeat(20) { quality = selector.onFrame(quality, frameMs = 50L) }
        assertEquals(SceneQuality.LOW, quality)
        repeat(20) { quality = selector.onFrame(quality, frameMs = 50L) }
        assertEquals(SceneQuality.STATIC, quality)
    }

    @Test
    fun hysteresisRequiresThreeSecondsBeforeUpgradeAndRecoversStepByStep() {
        val selector = SceneQualitySelector(isLowRam = false, sdkInt = 35)
        var quality = SceneQuality.STATIC
        repeat(299) { quality = selector.onFrame(quality, frameMs = 10L) }
        assertEquals(SceneQuality.STATIC, quality)
        quality = selector.onFrame(quality, frameMs = 10L)
        assertEquals(SceneQuality.LOW, quality)
        repeat(300) { quality = selector.onFrame(quality, frameMs = 10L) }
        assertEquals(SceneQuality.MEDIUM, quality)
        repeat(300) { quality = selector.onFrame(quality, frameMs = 10L) }
        assertEquals(SceneQuality.HIGH, quality)

        // 50Hz 屏幕正常帧≈20ms 也应计入恢复窗口，而不是被当作中段帧清零
        val fiftyHz = SceneQualitySelector(isLowRam = false, sdkInt = 35)
        var q50 = SceneQuality.LOW
        repeat(150) { q50 = fiftyHz.onFrame(q50, frameMs = 20L, targetFps = 50) }
        assertEquals(SceneQuality.MEDIUM, q50)
    }

    @Test
    fun resetHysteresisDropsPartialWindowWhenPaused() {
        val selector = SceneQualitySelector(isLowRam = false, sdkInt = 35)
        var quality = SceneQuality.HIGH
        repeat(10) { quality = selector.onFrame(quality, frameMs = 50L) }
        assertEquals(SceneQuality.HIGH, quality)
        selector.resetHysteresis()
        repeat(10) { quality = selector.onFrame(quality, frameMs = 50L) }
        assertEquals(SceneQuality.HIGH, quality)
    }

    @Test
    fun layerConfigDescribesToxicDeckAndAirlessSurfaceByQuality() {
        val highDeck = sceneLayerConfig(com.xinghou.core.model.SceneKind.HOT_JUPITER, "强风 云层", SceneQuality.HIGH)
        assertTrue(highDeck.cloudModel == "layered_cloud_deck")
        assertEquals(5, highDeck.cloudSteps)
        assertTrue(highDeck.cloudCover > 0.8f && highDeck.storm > 0.7f)
        assertEquals("dust_storm", highDeck.veilModel)

        val lowMoon = sceneLayerConfig(com.xinghou.core.model.SceneKind.MOON_NIGHT, "晴", SceneQuality.LOW)
        assertEquals("airless_space", lowMoon.skyModel)
        assertEquals("perspective_relief_craters", lowMoon.terrainModel)
        assertEquals("none", lowMoon.cloudModel)
        assertEquals(2, lowMoon.cloudSteps)
    }

    @Test
    fun midBudgetFrameBreaksContinuousWindow() {
        val selector = SceneQualitySelector(isLowRam = false, sdkInt = 35)
        var quality = SceneQuality.HIGH
        repeat(10) { quality = selector.onFrame(quality, frameMs = 50L) }
        assertEquals(SceneQuality.HIGH, quality)
        // 24ms 介于 16ms 预算与 32ms 降档阈值之间，打断连续慢帧累计
        quality = selector.onFrame(quality, frameMs = 24L)
        assertEquals(SceneQuality.HIGH, quality)
        repeat(10) { quality = selector.onFrame(quality, frameMs = 50L) }
        assertEquals(SceneQuality.HIGH, quality)
    }
}
