package com.xinghou.core.renderer

import com.xinghou.core.scene.SceneQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostModelTest {

    @Test
    fun postParamsFollowQualityTiers() {
        val high = postParamsFor(SceneQuality.HIGH)
        val medium = postParamsFor(SceneQuality.MEDIUM)
        val low = postParamsFor(SceneQuality.LOW)
        val stat = postParamsFor(SceneQuality.STATIC)

        assertTrue(high.bloomStrength > 0f)
        assertEquals(0f, medium.bloomStrength, 1e-6f)
        assertTrue(high.dither && high.aces)
        assertTrue(medium.dither && medium.aces)
        assertFalse(low.dither)
        assertTrue(low.aces)
        assertFalse(stat.dither)
        assertFalse(stat.aces)
        assertTrue(high.bloomRadius >= 1f)
        assertTrue(high.bloomThreshold in 0f..1f)
        assertEquals(high.exposure, low.exposure, 1e-6f)
    }

    @Test
    fun postAndBloomEnableFlagsMatchTiers() {
        assertTrue(postEnabled(SceneQuality.HIGH))
        assertTrue(postEnabled(SceneQuality.MEDIUM))
        assertTrue(postEnabled(SceneQuality.LOW))
        assertFalse(postEnabled(SceneQuality.STATIC))
        assertTrue(bloomEnabled(SceneQuality.HIGH))
        assertFalse(bloomEnabled(SceneQuality.MEDIUM))
        assertFalse(bloomEnabled(SceneQuality.LOW))
        assertFalse(bloomEnabled(SceneQuality.STATIC))
    }
}
