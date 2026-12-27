package com.xinghou.core.renderer

import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.SceneQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudModelTest {

    @Test
    fun cloudTypeForCoversRepresentativeScenes() {
        assertEquals(CloudParams.TYPE_CUMULUS, cloudTypeFor(SceneKind.EARTH_NIGHT_CLOUD))
        assertEquals(CloudParams.TYPE_CUMULUS, cloudTypeFor(SceneKind.VENUS_CLOUD))
        assertEquals(CloudParams.TYPE_DUST, cloudTypeFor(SceneKind.MARS_TWILIGHT))
        assertEquals(CloudParams.TYPE_BANDS, cloudTypeFor(SceneKind.JUPITER_BANDS))
        assertEquals(CloudParams.TYPE_BANDS, cloudTypeFor(SceneKind.EXO_SUB_NEPTUNE))
        assertEquals(CloudParams.TYPE_NONE, cloudTypeFor(SceneKind.MOON_NIGHT))
        assertEquals(CloudParams.TYPE_NONE, cloudTypeFor(SceneKind.SUN_PHOTOSPHERE))
        assertEquals(CloudParams.TYPE_NONE, cloudTypeFor(SceneKind.BLACK_HOLE))
    }

    @Test
    fun cloudParamsCoverageRespondsToWeatherAndDust() {
        val calm = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 0f, 5200.0, SceneQuality.HIGH)
        val snowy = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "降雪", 0f, 5200.0, SceneQuality.HIGH)
        val storm = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "雷暴", 0f, 5200.0, SceneQuality.HIGH)
        assertTrue(snowy.coverage > calm.coverage)
        assertTrue(storm.coverage > snowy.coverage)
        assertTrue(storm.density > calm.density)
        assertTrue(storm.wind > calm.wind)

        val marsCalm = cloudParamsFor(SceneKind.MARS_TWILIGHT, "晴", 0f, 0.0, SceneQuality.HIGH)
        val marsDust = cloudParamsFor(SceneKind.MARS_TWILIGHT, "尘暴", 1f, 0.0, SceneQuality.HIGH)
        assertTrue(marsDust.coverage > marsCalm.coverage)
        assertTrue(marsDust.density > marsCalm.density)
        assertTrue(marsDust.coverage <= 0.92f && marsDust.coverage >= 0.08f)

        val jupiterCalm = cloudParamsFor(SceneKind.JUPITER_BANDS, "晴", 0f, 0.0, SceneQuality.HIGH)
        val jupiterStorm = cloudParamsFor(SceneKind.JUPITER_BANDS, "强风 氨云", 0f, 0.0, SceneQuality.HIGH)
        assertTrue(jupiterStorm.coverage > jupiterCalm.coverage)
        assertEquals(CloudParams.TYPE_BANDS, jupiterStorm.type)

        val alpine = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", 0f, 5200.0, SceneQuality.HIGH)
        // 高山层积云使用近地平线 3D 体积薄板，不再铺满整个高度区间做 2D 全屏云场
        assertEquals(0.04f, alpine.altitude, 1e-6f)
        assertEquals(0.30f, alpine.thickness, 1e-6f)
        assertTrue(alpine.altitude + alpine.thickness < 0.62f)
        assertEquals(CloudParams.TYPE_ALPINE, alpine.type)
        val lowland = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "clear", 0f, 800.0, SceneQuality.HIGH)
        assertEquals(CloudParams.TYPE_CUMULUS, lowland.type)
    }

    @Test
    fun cloudStepsFollowQualityTiers() {
        // 动画档位共用完全相同的步进与自阴影预算，质量档只降分辨率；STATIC 不走 GL 云
        assertEquals(12, cloudStepsFor(SceneQuality.HIGH))
        assertEquals(12, cloudStepsFor(SceneQuality.MEDIUM))
        assertEquals(12, cloudStepsFor(SceneQuality.LOW))
        assertEquals(0, cloudStepsFor(SceneQuality.STATIC))
        assertEquals(3, cloudShadowStepsFor(SceneQuality.HIGH))
        assertEquals(3, cloudShadowStepsFor(SceneQuality.MEDIUM))
        assertEquals(3, cloudShadowStepsFor(SceneQuality.LOW))
        assertEquals(0, cloudShadowStepsFor(SceneQuality.STATIC))

        val high = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", 0f, 5200.0, SceneQuality.HIGH)
        val medium = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", 0f, 5200.0, SceneQuality.MEDIUM)
        val low = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", 0f, 5200.0, SceneQuality.LOW)
        val stat = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", 0f, 5200.0, SceneQuality.STATIC)
        assertEquals(12, high.steps)
        assertEquals(high.steps, medium.steps)
        assertEquals(high.steps, low.steps)
        assertEquals(0, stat.steps)
        assertEquals(3, high.shadowSteps)
        assertEquals(high.shadowSteps, low.shadowSteps)
        assertEquals(high.coverage, low.coverage, 1e-6f)
        assertEquals(high.density, low.density, 1e-6f)
    }

    @Test
    fun cloudParamsNoneSceneHasZeroBudget() {
        val moon = cloudParamsFor(SceneKind.MOON_NIGHT, "晴", 0f, 0.0, SceneQuality.HIGH)
        assertEquals(CloudParams.TYPE_NONE, moon.type)
        assertEquals(0, moon.steps)
        assertEquals(0, moon.shadowSteps)
        assertEquals(0f, moon.coverage, 1e-6f)
        assertEquals(0f, moon.density, 1e-6f)

        val sun = cloudParamsFor(SceneKind.SUN_PHOTOSPHERE, "耀斑", 0f, 0.0, SceneQuality.HIGH)
        assertEquals(CloudParams.TYPE_NONE, sun.type)
        assertEquals(0, sun.steps)
    }
}
