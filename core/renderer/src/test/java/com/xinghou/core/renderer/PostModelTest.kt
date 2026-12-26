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

        // 动画档位共用同一套后期参数，避免切档/暂停降采样时亮度与色调跳变
        assertEquals(high, medium)
        assertEquals(high, low)
        assertTrue(high.bloomStrength > 0f)
        assertTrue(high.dither && high.aces)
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
        assertTrue(bloomEnabled(SceneQuality.MEDIUM))
        assertTrue(bloomEnabled(SceneQuality.LOW))
        assertFalse(bloomEnabled(SceneQuality.STATIC))
    }
}
