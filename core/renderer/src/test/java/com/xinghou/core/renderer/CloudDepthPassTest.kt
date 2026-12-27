package com.xinghou.core.renderer

import androidx.compose.ui.unit.IntSize
import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.SceneQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudDepthPassTest {

    @Test
    fun cutProgressStaysInSafeRangeAndMovesSmoothly() {
        var prev = CloudDepthPass.cutProgress(0f)
        for (i in 1..100) {
            val p = CloudDepthPass.cutProgress(i / 100f)
            assertTrue("cut range $p", p in 0.2f..0.8f)
            assertTrue("cut continuous delta", kotlin.math.abs(p - prev) < 0.06f)
            prev = p
        }
        assertEquals(0.5f, CloudDepthPass.cutProgress(0f), 1e-4f)
        assertEquals(0.5f, CloudDepthPass.cutProgress(1f), 1e-4f)
    }

    @Test
    fun depthCuttingAlphaIsOneForNearCloudZeroForFarCloud() {
        val progress = 0.5f
        val smooth = CloudDepthPass.FOREGROUND_WINDOW
        assertEquals(1f, CloudDepthPass.depthCuttingAlpha(0.1f, progress, smooth), 1e-4f)
        assertEquals(0f, CloudDepthPass.depthCuttingAlpha(0.95f, progress, smooth), 1e-4f)
        val mid = CloudDepthPass.depthCuttingAlpha(progress, progress, smooth)
        assertTrue("soft edge mid $mid", mid in 0.35f..0.65f)
        // 单调递减
        var prev = 1.1f
        for (i in 0..20) {
            val a = CloudDepthPass.depthCuttingAlpha(i / 20f, progress, smooth)
            assertTrue("monotonic $i: $a vs $prev", a <= prev + 1e-4f)
            prev = a
        }
    }

    @Test
    fun overlaySurfaceIsStableAcrossQualityAndStepsScaleDown() {
        val high = CloudDepthPass.overlaySurfaceSize(1080, 2340, SceneQuality.HIGH)
        val med = CloudDepthPass.overlaySurfaceSize(1080, 2340, SceneQuality.MEDIUM)
        val low = CloudDepthPass.overlaySurfaceSize(1080, 2340, SceneQuality.LOW)
        assertTrue(high.width in 1 until 1080 && high.height in 1 until 2340)
        // 固定分辨率避免质量档切换触发 Surface/线程重建
        assertEquals(high, med)
        assertEquals(high, low)
        assertEquals(IntSize.Zero, CloudDepthPass.overlaySurfaceSize(1080, 2340, SceneQuality.STATIC))
        assertEquals(IntSize.Zero, CloudDepthPass.overlaySurfaceSize(0, 2340, SceneQuality.HIGH))

        val stepsHigh = CloudDepthPass.overlaySteps(SceneQuality.HIGH)
        val stepsMed = CloudDepthPass.overlaySteps(SceneQuality.MEDIUM)
        val stepsLow = CloudDepthPass.overlaySteps(SceneQuality.LOW)
        assertTrue(stepsHigh in 4..CloudDepthPass.MAX_FOREGROUND_STEPS)
        assertTrue(stepsLow <= stepsMed && stepsMed <= stepsHigh)
        assertEquals(0, CloudDepthPass.overlaySteps(SceneQuality.STATIC))
    }

    @Test
    fun cutEndSharesMainClampAndMovesWithProgress() {
        for (i in 0..40) {
            val p = CloudDepthPass.cutProgress(i / 40f)
            val end = CloudDepthPass.cutEnd(i / 40f)
            assertTrue("cutEnd range $end", end in 0.02f..0.95f)
            assertTrue("cutEnd must be after progress", end >= p - 1e-4f)
        }
    }

    @Test
    fun overlayActivatesOnlyForEarthCloudConditionsOnGles() {
        assertTrue(CloudDepthPass.overlayActiveFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", SceneQuality.HIGH, true))
        assertTrue(CloudDepthPass.overlayActiveFor(SceneKind.EARTH_NIGHT_CLOUD, "阴", SceneQuality.MEDIUM, true))
        assertTrue(CloudDepthPass.overlayActiveFor(SceneKind.EARTH_NIGHT_CLOUD, "雷阵雨", SceneQuality.LOW, true))
        assertFalse(CloudDepthPass.overlayActiveFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", SceneQuality.HIGH, true))
        assertFalse(CloudDepthPass.overlayActiveFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", SceneQuality.HIGH, false))
        assertFalse(CloudDepthPass.overlayActiveFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", SceneQuality.STATIC, true))
        assertFalse(CloudDepthPass.overlayActiveFor(SceneKind.MARS_TWILIGHT, "水冰云", SceneQuality.HIGH, true))
        // 高山走 alpine 2D 云，禁用 3D 前景层并回退 AGSL
        assertFalse(CloudDepthPass.overlayActiveFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", SceneQuality.HIGH, true, 5200.0))
        assertTrue(CloudDepthPass.overlayActiveFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", SceneQuality.HIGH, true, 1000.0))
    }
}
