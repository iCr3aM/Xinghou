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
        assertEquals(0.10f, alpine.altitude, 1e-6f)
        assertEquals(CloudParams.TYPE_CUMULUS, alpine.type)
    }

    @Test
    fun cloudStepsFollowQualityTiers() {
        assertEquals(12, cloudStepsFor(SceneQuality.HIGH))
        assertEquals(8, cloudStepsFor(SceneQuality.MEDIUM))
        assertEquals(4, cloudStepsFor(SceneQuality.LOW))
        assertEquals(0, cloudStepsFor(SceneQuality.STATIC))
        assertEquals(3, cloudShadowStepsFor(SceneQuality.HIGH))
        assertEquals(2, cloudShadowStepsFor(SceneQuality.MEDIUM))
        assertEquals(1, cloudShadowStepsFor(SceneQuality.LOW))
        assertEquals(0, cloudShadowStepsFor(SceneQuality.STATIC))
        assertTrue(cloudStepsFor(SceneQuality.HIGH) > cloudStepsFor(SceneQuality.MEDIUM))
        assertTrue(cloudStepsFor(SceneQuality.MEDIUM) > cloudStepsFor(SceneQuality.LOW))

        val high = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", 0f, 5200.0, SceneQuality.HIGH)
        val medium = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", 0f, 5200.0, SceneQuality.MEDIUM)
        val low = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", 0f, 5200.0, SceneQuality.LOW)
        val stat = cloudParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "多云", 0f, 5200.0, SceneQuality.STATIC)
        assertEquals(12, high.steps)
        assertEquals(8, medium.steps)
        assertEquals(4, low.steps)
        assertEquals(0, stat.steps)
        assertEquals(3, high.shadowSteps)
        assertEquals(1, low.shadowSteps)
        // 档位只降步数，不改变云量/密度等风格参数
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
