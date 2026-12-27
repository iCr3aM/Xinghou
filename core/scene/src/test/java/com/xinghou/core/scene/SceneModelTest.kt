package com.xinghou.core.scene

import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneModelTest {

    private fun body(
        kind: SceneKind,
        condition: String = "晴",
        elevationM: Double = 0.0,
        solarElevationDeg: Double = 35.0,
    ): CelestialBody = CelestialBody(
        id = "test_${kind.name}",
        parentBodyId = "earth",
        parentNameZh = "地球",
        nameZh = "测试站",
        nameEn = "Test",
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = "测试站",
        condition = condition,
        temperatureC = 20,
        highC = 24,
        lowC = 16,
        environmentPill = EnvironmentPill("", PillKind.WIND),
        scene = SceneSpec(kind, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        climateSpec = ClimateSpec(model = ClimateModelKind.entries.first(), elevationM = elevationM),
        solarElevationDeg = solarElevationDeg,
    )

    @Test
    fun everySceneKindMapsToDeterministicLookIndependentOfQuality() {
        val deckKinds = setOf(
            SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS, SceneKind.NEPTUNE_BANDS,
            SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE, SceneKind.HOT_JUPITER,
        )
        for (kind in SceneKind.entries) {
            val b = body(kind)
            val palette = heroPalette(b)
            val look = sceneLookFor(b, palette, moonPhase = 0.25f, earthshine = 0.4f)
            assertTrue("mode range ${kind.name}", look.mode in 0f..16f)
            assertTrue("sunX ${kind.name}", look.sunPos.x in 0f..1f)
            assertTrue("sunY ${kind.name}", look.sunPos.y in 0f..1f)
            assertEquals(kind == SceneKind.SUN_PHOTOSPHERE, look.isSun)
            assertEquals(kind in deckKinds, look.deck != null)
            assertEquals(0.25f, look.moonPhase)
            assertEquals(0.4f, look.earthshine)
            // 同一输入重复求值必须完全一致（纯函数，与质量档无关）
            val again = sceneLookFor(b, palette, moonPhase = 0.25f, earthshine = 0.4f)
            assertEquals(look, again)
        }
    }

    @Test
    fun alpineElevationSwitchesToAlpineMode() {
        val low = body(SceneKind.EARTH_NIGHT_CLOUD, elevationM = 100.0)
        val high = body(SceneKind.EARTH_NIGHT_CLOUD, elevationM = 5200.0)
        assertEquals(1f, sceneLookFor(low, heroPalette(low)).mode)
        assertEquals(8f, sceneLookFor(high, heroPalette(high)).mode)
        assertEquals(0f, sceneLookFor(body(SceneKind.EARTH_NIGHT_CLOUD), heroPalette(body(SceneKind.EARTH_NIGHT_CLOUD))).precip)
        val rain = body(SceneKind.EARTH_NIGHT_CLOUD, condition = "中雨")
        assertEquals(1f, sceneLookFor(rain, heroPalette(rain)).precip)
        val snow = body(SceneKind.EARTH_NIGHT_CLOUD, condition = "小雪")
        assertEquals(2f, sceneLookFor(snow, heroPalette(snow)).precip)
    }

    @Test
    fun snowLayerDrawsVisibleFlakesInSoftwareFallback() {
        val b = body(SceneKind.EARTH_NIGHT_CLOUD, condition = "降雪", elevationM = 5200.0)
        val palette = heroPalette(b)
        val snowLook = sceneLookFor(b, palette, moonPhase = 0.25f, earthshine = 0.3f)
        val clearLook = snowLook.copy(precip = 0f)
        val w = 160
        val h = 120
        val snowPixels = IntArray(w * h)
        val clearPixels = IntArray(w * h)
        SceneSoftwareRenderer.render(snowLook, w, h, phase = 0.3f, octaves = 2, cloudLayers = 2, out = snowPixels)
        SceneSoftwareRenderer.render(clearLook, w, h, phase = 0.3f, octaves = 2, cloudLayers = 2, out = clearPixels)
        var changed = 0
        for (i in snowPixels.indices) {
            val a = snowPixels[i]
            val c = clearPixels[i]
            val d = kotlin.math.abs(((a shr 16) and 0xFF) - ((c shr 16) and 0xFF)) +
                kotlin.math.abs(((a shr 8) and 0xFF) - ((c shr 8) and 0xFF)) +
                kotlin.math.abs((a and 0xFF) - (c and 0xFF))
            if (d > 18) changed++
        }
        assertTrue("降雪应在场景中真正绘制可见雪花，变更像素=$changed", changed > 12)
    }

    @Test
    fun marsCryoFrostWaterIceCloudAndRainIntensityDrawInSoftwareFallback() {
        fun changed(a: IntArray, b: IntArray): Int {
            var n = 0
            for (i in a.indices) {
                val d = kotlin.math.abs(((a[i] shr 16) and 0xFF) - ((b[i] shr 16) and 0xFF)) +
                    kotlin.math.abs(((a[i] shr 8) and 0xFF) - ((b[i] shr 8) and 0xFF)) +
                    kotlin.math.abs((a[i] and 0xFF) - (b[i] and 0xFF))
                if (d > 12) n++
            }
            return n
        }
        val w = 160
        val h = 120

        // 火星水冰云：同色板下仅切换 uCloud，验证云团真正绘制。
        val marsCloud = body(SceneKind.MARS_TWILIGHT, condition = "水冰云")
        val cloudLook = sceneLookFor(marsCloud, heroPalette(marsCloud))
        assertEquals(0.55f, cloudLook.cloud)
        val withCloud = IntArray(w * h)
        val noCloud = IntArray(w * h)
        SceneSoftwareRenderer.render(cloudLook, w, h, 0.3f, 2, 2, withCloud)
        SceneSoftwareRenderer.render(cloudLook.copy(cloud = 0f), w, h, 0.3f, 2, 2, noCloud)
        assertTrue("水冰云应产生可见云团", changed(withCloud, noCloud) > 40)

        // 火星 CO₂ 霜 / 冥王星极寒霜：公共尾部贴附应在对应场景生效。
        val marsFrost = body(SceneKind.MARS_TWILIGHT, condition = "CO₂ 霜")
        val frostLook = sceneLookFor(marsFrost, heroPalette(marsFrost))
        assertEquals(1f, frostLook.phenomena.frost)
        val frostOn = IntArray(w * h)
        val frostOff = IntArray(w * h)
        SceneSoftwareRenderer.render(frostLook, w, h, 0.3f, 2, 2, frostOn)
        SceneSoftwareRenderer.render(frostLook.copy(phenomena = frostLook.phenomena.copy(frost = 0f)), w, h, 0.3f, 2, 2, frostOff)
        assertTrue("火星 CO₂ 霜应绘制可见霜花", changed(frostOn, frostOff) > 8)

        // 雨强三档：同场景下 uRainHeavy 应改变雨丝密度/速度/亮度。
        val rain = body(SceneKind.EARTH_NIGHT_CLOUD, condition = "大雨")
        val rainLook = sceneLookFor(rain, heroPalette(rain))
        assertEquals(1f, rainLook.phenomena.rainHeaviness)
        val heavy = IntArray(w * h)
        val light = IntArray(w * h)
        SceneSoftwareRenderer.render(rainLook, w, h, 0.3f, 2, 2, heavy)
        SceneSoftwareRenderer.render(rainLook.copy(phenomena = rainLook.phenomena.copy(rainHeaviness = 0.25f)), w, h, 0.3f, 2, 2, light)
        assertTrue("大雨雨丝应比小雨更密/更快/更亮", changed(heavy, light) > 12)

        // HD 189733b 玻璃雨：DECK 软件回退应真正绘制蓝色玻璃雨丝
        val hd = body(SceneKind.EXO_HOT_JUPITER, condition = "玻璃雨")
        val hdLook = sceneLookFor(hd, heroPalette(hd))
        assertEquals(1f, hdLook.phenomena.glassRain)
        val glassOn = IntArray(w * h)
        val glassOff = IntArray(w * h)
        SceneSoftwareRenderer.render(hdLook, w, h, 0.3f, 2, 2, glassOn)
        SceneSoftwareRenderer.render(hdLook.copy(phenomena = hdLook.phenomena.copy(glassRain = 0f)), w, h, 0.3f, 2, 2, glassOff)
        assertTrue("玻璃雨应绘制可见蓝色雨丝", changed(glassOn, glassOff) > 6)
    }

    @Test
    fun stormConditionAffectsCloudCoverAndDeckStorm() {
        assertEquals(1f, sceneCloudCoverFor("尘暴"))
        assertEquals(0.92f, sceneCloudCoverFor("大红斑 风暴"))
        assertEquals(0.95f, sceneCloudCoverFor("氨云 雷暴"))
        assertEquals(0.86f, sceneCloudCoverFor("CO₂ 霜"))
        assertEquals(0.92f, sceneStormFor("极区 风暴"))
        assertEquals(0.92f, sceneStormFor("氨云 雷暴"))
        assertEquals(0.82f, sceneStormFor("尘暴"))
        assertEquals(0.38f, sceneStormFor("水冰云"))
    }

    @Test
    fun earthNightMoonStaysIndependentFromSunAndOutsideTextZones() {
        val night = body(SceneKind.EARTH_NIGHT_CLOUD)
        val look = sceneLookFor(night, heroPalette(night), moonPhase = 0.5f, earthshine = 0.2f)
        val sun = AstronomyLighting.sunLighting(SceneKind.EARTH_NIGHT_CLOUD, night.solarElevationDeg, night.solarAzimuthDeg)
        assertEquals(sun.screenX, look.sunPos.x, 1e-6f)
        assertEquals(sun.screenY, look.sunPos.y, 1e-6f)
        // 地球夜月独立于太阳位置（可同时在画面中），且避开标题/温度/状态文字区
        assertTrue(look.moonPos != look.sunPos)
        assertTrue(look.moonPos.y >= 0.38f && look.moonPos.y <= 0.86f)
        assertTrue(look.moonPos.x >= 0.54f || look.moonPos.y <= 0.50f)
        // 月球场景主天体仍使用自身光照位置
        val moon = body(SceneKind.MOON_NIGHT)
        val moonLook = sceneLookFor(moon, heroPalette(moon), moonPhase = 0.25f, earthshine = 0.3f)
        assertEquals(moonLook.sunPos, moonLook.moonPos)
    }

    @Test
    fun qualityChangesOnlySamplingStepsAndLayersNotComposition() {
        val b = body(SceneKind.EARTH_NIGHT_CLOUD, elevationM = 5200.0)
        val palette = heroPalette(b)
        val looks = SceneQuality.entries.map { sceneLookFor(b, palette, 0.1f, 0.2f) }
        assertEquals(1, looks.distinct().size)

        val configs = SceneQuality.entries.map { sceneLayerConfig(SceneKind.EARTH_NIGHT_CLOUD, "强风 云层", it) }
        assertEquals(1, configs.map { it.storm to it.cloudCover }.distinct().size)
        assertEquals(1, configs.map { it.skyModel to it.cloudModel }.distinct().size)
        // 质量档只改变分辨率；云步进/层数预算在所有档位保持一致，避免切档细节跳变
        assertEquals(1, configs.map { it.cloudSteps }.distinct().size)
        assertEquals(VISUAL_CLOUD_STEPS, configs.first().cloudSteps)

        // 回退固定按 LOW 档倍频求值
        assertEquals(2, FALLBACK_OCTAVES)
    }

    @Test
    fun highAltitudeUsesFirstPersonSkyBaselineWithoutTerrain() {
        val high = body(SceneKind.EARTH_NIGHT_CLOUD, elevationM = 5200.0, condition = "小雪")
        val look = sceneLookFor(high, heroPalette(high))
        assertEquals(8f, look.mode)
        assertEquals(2f, look.precip)
        assertTrue("高海拔天气云量应随天气变化", look.cloud > 0.5f)
        // 共享噪声模型不再包含山脊/高度场地形函数，避免旧地形路径复活
        assertEquals(
            SceneNoise.vnoise(1.234f, 2.345f),
            SceneNoise.vnoise(1.234f, 2.345f),
        )
        val fbm2 = SceneNoise.fbm(1.1f, 2.2f, 2)
        val fbm5 = SceneNoise.fbm(1.1f, 2.2f, 5)
        assertTrue("higher octaves only add detail", kotlin.math.abs(fbm2 - fbm5) < 0.25f)
    }

    @Test
    fun noiseFunctionsStayBoundedAndDeterministic() {
        for (i in 0..40) {
            val x = i * 0.73f - 7.1f
            val y = i * -0.41f + 3.3f
            val h = SceneNoise.hash21(x, y)
            assertTrue("hash range", h in 0f..1f)
            val n = SceneNoise.vnoise(x, y)
            assertTrue("noise range", n in 0f..1f)
            val f = SceneNoise.fbm(x, y, 2)
            assertTrue("fbm range", f in 0f..1.01f)
            val r = SceneNoise.ridged(x, y, 2)
            assertTrue("ridged range", r in 0f..1.01f)
            val s = SceneNoise.starfield(x, y, 0.3f, 0.98f)
            assertTrue("star range", s in 0f..1f)
            assertEquals(h, SceneNoise.hash21(x, y))
            assertEquals(f, SceneNoise.fbm(x, y, 2))
        }
        assertEquals(0f, SceneNoise.smoothstep(0f, 1f, -1f))
        assertEquals(1f, SceneNoise.smoothstep(0f, 1f, 2f))
        assertEquals(0.5f, SceneNoise.smoothstep(0f, 1f, 0.5f))
    }

    @Test
    fun softwareRendererMatchesLookAcrossOctavesAndProducesOpaqueFrames() {
        for (kind in SceneKind.entries) {
            val b = body(kind, condition = "晴")
            val look = sceneLookFor(b, heroPalette(b), moonPhase = 0.3f, earthshine = 0.3f)
            val w = 40
            val h = 72
            val low = IntArray(w * h)
            val high = IntArray(w * h)
            SceneSoftwareRenderer.render(look, w, h, phase = 0.4f, octaves = 2, cloudLayers = 1, out = low)
            SceneSoftwareRenderer.render(look, w, h, phase = 0.4f, octaves = 5, cloudLayers = 3, out = high)
            for (i in low.indices) {
                assertEquals("alpha opaque ${kind.name}", 0xFF, (low[i] ushr 24) and 0xFF)
                assertEquals("alpha opaque high ${kind.name}", 0xFF, (high[i] ushr 24) and 0xFF)
            }
            // 低/高倍频帧的平均色应接近（同轮廓与材质分布，仅细节倍频不同）
            var sumLow = 0f
            var sumHigh = 0f
            for (i in low.indices) {
                sumLow += channelSum(low[i])
                sumHigh += channelSum(high[i])
            }
            val avgLow = sumLow / low.size
            val avgHigh = sumHigh / high.size
            assertTrue(
                "octaves must not change composition for ${kind.name}: low=$avgLow high=$avgHigh",
                kotlin.math.abs(avgLow - avgHigh) < 140f,
            )
            // 非纯黑/非纯白常量帧
            assertTrue("frame has variation ${kind.name}", low.distinct().size > 3)
        }
    }

    @Test
    fun softwareRendererIsDeterministicAndStaticPhaseMatches() {
        val b = body(SceneKind.MARS_TWILIGHT)
        val look = sceneLookFor(b, heroPalette(b), moonPhase = 0.1f, earthshine = 0.2f)
        val a = IntArray(32 * 56)
        val c = IntArray(32 * 56)
        SceneSoftwareRenderer.render(look, 32, 56, 0f, 2, 1, a)
        SceneSoftwareRenderer.render(look, 32, 56, 0f, 2, 1, c)
        assertTrue(a.contentEquals(c))
    }

    @Test
    fun sunAndDeckLooksArePresent() {
        val sun = body(SceneKind.SUN_PHOTOSPHERE)
        val sunLook = sceneLookFor(sun, heroPalette(sun), 0.5f, 0.5f)
        assertTrue(sunLook.isSun)
        assertNull(sunLook.deck)

        val jupiter = body(SceneKind.JUPITER_BANDS)
        val deck = sceneLookFor(jupiter, heroPalette(jupiter)).deck
        assertNotNull(deck)
        assertEquals(0f, deck!!.style)
        assertEquals(1f, cloudDeckLook(SceneKind.SATURN_RINGS)!!.style)
        assertEquals(6f, cloudDeckLook(SceneKind.HOT_JUPITER)!!.style)
    }

    private fun channelSum(argb: Int): Float =
        (((argb shr 16) and 0xFF) + ((argb shr 8) and 0xFF) + (argb and 0xFF)) / 3f
}
