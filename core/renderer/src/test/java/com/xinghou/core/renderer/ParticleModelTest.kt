package com.xinghou.core.renderer

import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.SceneQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticleModelTest {

    @Test
    fun particleTypeForCoversConditions() {
        assertEquals(ParticleParams.TYPE_RAIN, particleTypeFor("小雨"))
        assertEquals(ParticleParams.TYPE_RAIN, particleTypeFor("铁雨 傍晚"))
        assertEquals(ParticleParams.TYPE_RAIN, particleTypeFor("甲烷雨"))
        assertEquals(ParticleParams.TYPE_SNOW, particleTypeFor("降雪"))
        assertEquals(ParticleParams.TYPE_SNOW, particleTypeFor("中雪"))
        assertEquals(ParticleParams.TYPE_DUST, particleTypeFor("尘暴"))
        assertEquals(ParticleParams.TYPE_DUST, particleTypeFor("晴 扬尘"))
        assertEquals(ParticleParams.TYPE_DUST, particleTypeFor("高尘"))
        assertEquals(ParticleParams.TYPE_DUST, particleTypeFor("橙色霾"))
        assertEquals(ParticleParams.TYPE_NONE, particleTypeFor("晴"))
        assertEquals(ParticleParams.TYPE_NONE, particleTypeFor("晴 无大气"))
        assertEquals(ParticleParams.TYPE_NONE, particleTypeFor("氨云"))
    }

    @Test
    fun particleParamsRespondToConditionIntensity() {
        val rain = particleParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "小雨", SceneQuality.HIGH)
        val storm = particleParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "雷暴", SceneQuality.HIGH)
        assertEquals(ParticleParams.TYPE_RAIN, rain.type)
        assertTrue(storm.speed > rain.speed)
        assertTrue(storm.wind > rain.wind)
        assertTrue(storm.opacity > rain.opacity)
        assertTrue(rain.count > 0)
        assertTrue(rain.opacity <= 1f)

        val snow = particleParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "降雪", SceneQuality.HIGH)
        assertEquals(ParticleParams.TYPE_SNOW, snow.type)
        assertTrue(snow.speed < rain.speed)
        assertTrue(snow.size < rain.size)

        val dust = particleParamsFor(SceneKind.MARS_TWILIGHT, "晴 扬尘", SceneQuality.HIGH)
        assertEquals(ParticleParams.TYPE_DUST, dust.type)
        assertTrue(dust.wind > snow.wind)
        assertTrue(dust.opacity < snow.opacity)

        val titan = particleParamsFor(SceneKind.TITAN, "橙色霾", SceneQuality.HIGH)
        assertEquals(ParticleParams.TYPE_DUST, titan.type)
        assertTrue(dust.colorArgb != titan.colorArgb)

        val iron = particleParamsFor(SceneKind.EXO_HOT_JUPITER, "铁雨 傍晚", SceneQuality.HIGH)
        assertEquals(ParticleParams.TYPE_RAIN, iron.type)
        assertTrue(rain.colorArgb != iron.colorArgb)
    }

    @Test
    fun particleCountFollowsQualityTiers() {
        assertEquals(0, particleCountFor(ParticleParams.TYPE_NONE, SceneQuality.HIGH))
        val high = particleParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "小雨", SceneQuality.HIGH)
        val medium = particleParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "小雨", SceneQuality.MEDIUM)
        val low = particleParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "小雨", SceneQuality.LOW)
        val stat = particleParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "小雨", SceneQuality.STATIC)
        // 动画档位共用完整密度（低档只降采样），STATIC 不走 GL 粒子
        assertEquals(high.count, medium.count)
        assertEquals(high.count, low.count)
        assertTrue(low.count > 0)
        assertEquals(0, stat.count)
        assertEquals(0f, stat.opacity, 1e-6f)
        assertEquals(720, high.count)
        assertEquals(high.type, low.type)
        assertEquals(high.colorArgb, low.colorArgb)
        assertEquals(high.size, low.size, 1e-6f)
    }

    @Test
    fun particleParamsNoneForClearWeather() {
        val clear = particleParamsFor(SceneKind.EARTH_NIGHT_CLOUD, "晴", SceneQuality.HIGH)
        assertEquals(ParticleParams.TYPE_NONE, clear.type)
        assertEquals(0, clear.count)
        assertEquals(0f, clear.speed, 1e-6f)
        val moon = particleParamsFor(SceneKind.MOON_NIGHT, "晴 无大气", SceneQuality.HIGH)
        assertEquals(ParticleParams.TYPE_NONE, moon.type)
        assertEquals(0, moon.count)
        // 金星硫酸云无降水粒子（即使条件含“酸雨”）
        val venus = particleParamsFor(SceneKind.VENUS_CLOUD, "硫酸云 酸雨", SceneQuality.HIGH)
        assertEquals(ParticleParams.TYPE_NONE, venus.type)
        assertEquals(0, venus.count)
    }
}
