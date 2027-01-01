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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WeatherSceneModelTest {
    @Test fun continuousFieldsShareExactIntegerCorners() {
        val shader = com.xinghou.core.weatherscene.gl.SceneShaders.FRAGMENT
        val noise = shader.substringAfter("float vnoise(vec2 p)").substringBefore("float fbm2")
        assertTrue(shader.contains("precision highp int;"))
        assertFalse(noise.contains("hash21("))
        assertEquals(4, noise.split("latticeValue(").size - 1)
    }

    @Test fun cardUsesHeroWindowWithoutDistortingWorldUnits() {
        for (aspect in listOf(1.2f, 3.2f, 4f, 6f)) {
            val span = com.xinghou.core.weatherscene.gl.sceneSpan(aspect, opaque = true)
            assertEquals(0.72f, span * aspect, 0.0001f)
            assertEquals(1f, com.xinghou.core.weatherscene.gl.sceneSpan(aspect, opaque = false))
        }
        assertEquals(1f, com.xinghou.core.weatherscene.gl.sceneSpan(0.5f, opaque = true))
    }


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

    private fun sky(kind: SceneKind, weather: String, elevation: Double = -36.0, id: String = "test") =
        FramePlanner.plan(WeatherSceneAdapter.from(body(id, kind, weather, elevation)), QualityTier.HIGH)

    @Test
    fun foregroundIsTransparentBeforeTheHeroClip() {
        var previous = 1f
        for (i in 0..100) {
            val alpha = TransitionMask.foregroundAlpha(i / 100f)
            assertTrue(alpha in 0f..previous && previous - alpha < 0.05f)
            if (i >= 98) assertEquals(0f, alpha, 0f)
            previous = alpha
        }
    }

    @Test
    fun staticFallbackDoesNotLeakClearEarthCloudsIntoOtherEnvironments() {
        fun fallback(kind: SceneKind, weather: String = "晴") = FramePlanner.plan(
            WeatherSceneAdapter.from(body(kind = kind, condition = weather)), QualityTier.STATIC,
        ).staticOverlayName()
        for (kind in SceneKind.entries) {
            if (WeatherSceneAdapter.modeFor(kind) != SceneMode.ATMOSPHERE) assertNull(kind.name, fallback(kind))
        }
        assertNotNull(fallback(SceneKind.EARTH_NIGHT_CLOUD))
        assertEquals("glass_rain", fallback(SceneKind.EXO_HOT_JUPITER, "玻璃雨"))
        assertEquals("iron_rain", fallback(SceneKind.HOT_JUPITER, "铁雨"))
        fun haze(parent: String) = WeatherSceneAdapter.from(
            body(kind = SceneKind.PLUTO_ICE).copy(parentBodyId = parent),
        ).phenomena.thinHaze
        assertEquals(0f, haze("comet_67p"), 0f)
        assertEquals(1f, haze("pluto"), 0f)
    }

    @Test
    fun bareRockProfilesDoNotAcquireGenericExoplanetClouds() {
        for (id in listOf("trappist_1b", "trappist_1c", "lhs_3844b")) {
            val bare = body(id, SceneKind.EXO_ROCKY, "昼面 灼热").copy(
                specialSpec = com.xinghou.core.model.SpecialSpec(pattern = "BARE_ROCK", baseTempK = 490.0),
            )
            val plan = FramePlanner.plan(WeatherSceneAdapter.from(bare), QualityTier.HIGH)
            assertEquals(SkyVisibility.AIRLESS, plan.skyVisibility)
            assertEquals(CloudMorph.NONE, plan.cloudMorph)
            assertNull(plan.staticOverlayName())
        }
    }

    @Test
    fun starsRespectAirAndObscuration() {
        val earth = SceneKind.EARTH_NIGHT_CLOUD
        val clear = sky(earth, "晴")
        assertTrue(clear.starIntensity > 0.6f)
        assertTrue(sky(earth, "多云").starIntensity < clear.starIntensity)
        assertEquals(0f, sky(earth, "暴雪").starIntensity, 0f)
        assertEquals(0f, sky(earth, "浓雾").starIntensity, 0f)
        assertEquals(0f, sky(SceneKind.MARS_TWILIGHT, "尘暴").starIntensity, 0f)
        assertEquals(0f, sky(SceneKind.MARS_TWILIGHT, "晴").phenomena.blueSunset, 0f)
        for (kind in SceneKind.entries) {
            val plan = sky(kind, "晴")
            if (plan.mode != SceneMode.ATMOSPHERE) assertEquals(kind.name, 0f, plan.hazeDensity, 0f)
        }
    }

    @Test
    fun condensationIsNotAutomaticallyPrecipitation() {
        assertEquals(PrecipKind.NONE, sky(SceneKind.EARTH_NIGHT_CLOUD, "晴 霜").precip.kind)
        assertEquals(PrecipKind.NONE, sky(SceneKind.VENUS_CLOUD, "硫酸云 云内放电").precip.kind)
        assertEquals(PrecipKind.NONE, sky(SceneKind.LAVA_PLANET, "岩浆洋").precip.kind)
        assertEquals(PrecipKind.NONE, sky(SceneKind.LAVA_PLANET, "岩浆海").precip.kind)
        assertEquals(PrecipKind.NONE, sky(SceneKind.MOON_NIGHT, "雨").precip.kind)
        assertEquals(PrecipKind.METHANE_RAIN, sky(SceneKind.TITAN, "甲烷雨").precip.kind)
        assertEquals(PrecipKind.GLASS_RAIN, sky(SceneKind.EXO_HOT_JUPITER, "玻璃雨").precip.kind)
        assertEquals(PrecipKind.IRON_RAIN, sky(SceneKind.HOT_JUPITER, "铁雨 傍晚").precip.kind)
        assertEquals(PrecipKind.ROCK_RAIN, sky(SceneKind.LAVA_PLANET, "岩雨").precip.kind)
        assertEquals(WeatherPreset.PARTLY, sky(SceneKind.EARTH_NIGHT_CLOUD, "晴间多云").preset)
    }

    @Test
    fun localActivityAndMeasuredCrosswindAreNotFixedDecorations() {
        val solar = SceneKind.SUN_PHOTOSPHERE
        assertTrue(sky(solar, "光球 活跃").phenomena.solarActivity > sky(solar, "日冕 宁静").phenomena.solarActivity)
        val ice = SceneKind.ENCELADUS
        assertTrue(sky(ice, "冰喷泉 增强", id = "enceladus").phenomena.geyser >
            sky(ice, "冰喷泉 减弱", id = "enceladus").phenomena.geyser)
        assertEquals(0f, sky(ice, "冰喷泉 增强", id = "europa").phenomena.geyser, 0f)
        fun slope(dir: Int) = FramePlanner.plan(WeatherSceneAdapter.from(body().copy(
            wind = com.xinghou.core.model.WindInfo(8.0, directionDeg = dir),
        )), QualityTier.HIGH).precip.windSlope
        assertTrue(slope(90) > 0f && slope(270) < 0f)
        assertEquals(0f, slope(180), 1e-5f)
    }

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
    fun cloudBankRecipesCoverThreeTypesAndTierLimits() {
        val overcast = WeatherPresets.cloudBankRecipe(WeatherPreset.OVERCAST)
        assertTrue(overcast.isNotEmpty())
        assertTrue(overcast.all { it.bank == WeatherPresets.BANK_OVERCAST })
        val thunder = WeatherPresets.cloudBankRecipe(WeatherPreset.THUNDER)
        assertTrue(thunder.any { it.bank == WeatherPresets.BANK_CUMULONIMBUS })
        assertTrue(thunder.any { it.bank == WeatherPresets.BANK_OVERCAST })
        val partly = WeatherPresets.cloudBankRecipe(WeatherPreset.PARTLY)
        assertTrue(partly.any { it.bank == WeatherPresets.BANK_THIN })
        assertTrue(partly.any { it.bank == WeatherPresets.BANK_CUMULONIMBUS })
        for (preset in WeatherPreset.values()) {
            for (layer in WeatherPresets.cloudBankRecipe(preset)) {
                assertTrue(layer.bank in 0..2)
                assertTrue(layer.alpha in 0f..1f)
                assertTrue(layer.scaleW in 0.5f..2.0f)
            }
            assertTrue(WeatherPresets.cloudBankLayersFor(preset, QualityTier.HIGH).size <= 3)
            assertTrue(WeatherPresets.cloudBankLayersFor(preset, QualityTier.LITE).size <= 1)
            assertTrue(WeatherPresets.cloudBankLayersFor(preset, QualityTier.STATIC).isEmpty())
        }
        assertEquals(
            WeatherPresets.cloudBankLayersFor(WeatherPreset.THUNDER, QualityTier.HIGH),
            WeatherPresets.cloudBankLayersFor(WeatherPreset.THUNDER, QualityTier.HIGH),
        )
        assertEquals(2, WeatherPresets.cloudBankLayersFor(WeatherPreset.THUNDER, QualityTier.MEDIUM).size)
    }

    @Test
    fun skyVisibilityMatchesSceneKinds() {
        assertEquals(SkyVisibility.OPEN_SKY, WeatherSceneAdapter.visibilityFor(SceneKind.EARTH_NIGHT_CLOUD))
        assertEquals(SkyVisibility.OPEN_SKY, WeatherSceneAdapter.visibilityFor(SceneKind.MARS_TWILIGHT))
        assertEquals(SkyVisibility.HAZE_SKY, WeatherSceneAdapter.visibilityFor(SceneKind.VENUS_CLOUD))
        assertEquals(SkyVisibility.AIRLESS, WeatherSceneAdapter.visibilityFor(SceneKind.MOON_NIGHT))
        assertEquals(SkyVisibility.AIRLESS, WeatherSceneAdapter.visibilityFor(SceneKind.MERCURY_SOLAR))
        assertEquals(SkyVisibility.GAS_OPAQUE, WeatherSceneAdapter.visibilityFor(SceneKind.JUPITER_BANDS))
        assertEquals(SkyVisibility.GAS_OPAQUE, WeatherSceneAdapter.visibilityFor(SceneKind.SATURN_RINGS))
        assertEquals(SkyVisibility.EMISSIVE, WeatherSceneAdapter.visibilityFor(SceneKind.SUN_PHOTOSPHERE))
        for (kind in SceneKind.values()) {
            val b = body(id = "vis-${kind.name}", kind = kind, condition = "晴", elevationDeg = 30.0)
            val spec = WeatherSceneAdapter.from(b, heroPalette(b), epochMillis = 1_700_000_000_000L)
            val plan = FramePlanner.plan(spec, QualityTier.HIGH)
            when (spec.skyVisibility) {
                SkyVisibility.GAS_OPAQUE -> {
                    assertEquals(0f, plan.starIntensity, 1e-4f)
                    assertTrue(plan.cloudBankLayers.isEmpty())
                }
                SkyVisibility.HAZE_SKY -> assertEquals(0f, plan.starIntensity, 1e-4f)
                else -> Unit
            }
        }
    }

    @Test
    fun halfScrolledHeroRetainsHalfItsFadeRangeAcrossScreenSizes() {
        for (hero in listOf(0.32f, 0.48f, 0.75f)) {
            val full = TransitionMask.fadeRange(hero, 0f).second
            assertEquals(full / 2f, TransitionMask.fadeRange(hero, 0.5f).second, 0.0001f)
            assertEquals(0f, TransitionMask.fadeRange(hero, 1f).second, 0f)
        }
    }

    @Test
    fun liveSwipeKeepsEachViewportAndCollapsesToOnePassAtBothEnds() {
        val b = body()
        val plan = FramePlanner.plan(WeatherSceneAdapter.from(b, heroPalette(b)), QualityTier.HIGH)
        val left = ScenePage(plan, 1f)
        val right = ScenePage(plan.copy(bodyId = "other"), 0.15f)
        fun frame(t: Float) = SceneFrame.between(left, right, t, 0.62f)
        assertEquals(SceneFrame.single(left, 0.62f), frame(0f))
        assertEquals(SceneFrame.single(right, 0.62f), frame(1f))
        assertFalse(frame(0f).visible)
        assertTrue(frame(0.01f).visible)
        assertTrue(frame(1f).visible)
        assertEquals(0.5f, frame(0.5f).rightWeight, 0.0001f)
        for (i in 1..99) {
            val t = i / 100f
            val swipe = frame(t)
            assertEquals(left, swipe.left)
            assertEquals(right, swipe.right)
            assertEquals(1f, swipe.rightWeight + frame(1f - t).rightWeight, 0.0001f)
            assertEquals(t, swipe.leftOffset, 0f)
            assertEquals(t - 1f, swipe.rightOffset, 0f)
        }
        assertEquals(SceneFrame.single(left, 0.62f), SceneFrame.between(left, left, 0.5f, 0.62f))
    }

    @Test
    fun liveSceneClockDoesNotReseedOnSettlementOrSnapshotBucketChange() {
        val clock = SceneClock(1_700_000_000_000L)
        val start = clock.time("earth")
        clock.advance(19.99f)
        val before = clock.time("earth")
        clock.time("moon")
        clock.advance(0.02f)
        val after = clock.time("earth")
        assertEquals(0.02f, after - before, 0.0002f)
        assertEquals(start + 20f, clock.snapshotTime("earth", 20f), 0.0002f)
        assertEquals(after, clock.time("earth"), 0f)
        assertTrue(QualityTier.HIGH.liveSwipe && QualityTier.MEDIUM.liveSwipe)
        assertFalse(QualityTier.LOW.liveSwipe || QualityTier.LITE.liveSwipe || QualityTier.STATIC.liveSwipe)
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
        assertTrue(highA.cloudBankLayers.size >= low.cloudBankLayers.size)
        assertTrue(low.cloudBankLayers.size <= 2)
        assertTrue(lite.cloudBankLayers.size <= 1)
        assertTrue(stat.cloudBankLayers.isEmpty())
        assertTrue(highA.cloudBankLayers.all { it.alpha in 0f..1f && it.bank in 0..2 })
        assertTrue(highA.cloudCover in 0f..1f)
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
            for (layer in plan.cloudBankLayers) {
                assertTrue(layer.bank in 0..2)
                assertTrue(layer.alpha in 0f..1f)
            }
        }
    }

    @Test
    fun sunScreenPositionFollowsAzimuthAndElevation() {
        val noon = WeatherSceneAdapter.screenSunPosition(45.0, 180.0)
        val low = WeatherSceneAdapter.screenSunPosition(5.0, 180.0)
        val east = WeatherSceneAdapter.screenSunPosition(30.0, 90.0)
        val west = WeatherSceneAdapter.screenSunPosition(30.0, 270.0)
        assertTrue(kotlin.math.abs(noon.first - 0.5f) < 0.02f)
        assertTrue(noon.second < low.second)
        assertTrue(east.first < 0.5f)
        assertTrue(west.first > 0.5f)
        assertTrue(noon.second in 0.08f..0.46f)
        val dayBody = body(id = "sun-day", kind = SceneKind.MARS_TWILIGHT, condition = "水冰云", elevationDeg = 25.0)
        val daySpec = WeatherSceneAdapter.from(dayBody, heroPalette(dayBody), epochMillis = 1_700_000_000_000L)
        assertTrue(daySpec.illuminator.visible)
        // 通用光照天体：只要场景存在照明就显示发光体，不再按太阳高度角隐藏
        val nightBody = body(id = "sun-night", kind = SceneKind.MARS_TWILIGHT, condition = "水冰云", elevationDeg = -15.0)
        val nightSpec = WeatherSceneAdapter.from(nightBody, heroPalette(nightBody), epochMillis = 1_700_000_000_000L)
        assertTrue(nightSpec.illuminator.visible)
        val gasBody = body(id = "gas", kind = SceneKind.JUPITER_BANDS, condition = "氨云 雷暴", elevationDeg = 40.0)
            .copy(parentBodyId = "jupiter")
        val gasSpec = WeatherSceneAdapter.from(gasBody, heroPalette(gasBody), epochMillis = 1_700_000_000_000L)
        assertTrue(gasSpec.illuminator.visible)
        assertEquals(IlluminatorKind.STAR, gasSpec.illuminator.kind)
        assertTrue(gasSpec.sunAngularDeg in 0.09f..0.11f)
        assertTrue(kotlin.math.abs(gasSpec.starIntensity) < 1e-4f)
        fun angular(parent: String): Float = WeatherSceneAdapter.sunAngularDiameterDeg(
            body(id = "sun-$parent", kind = SceneKind.MARS_TWILIGHT, condition = "水冰云", elevationDeg = 20.0)
                .copy(parentBodyId = parent),
        )
        assertTrue(kotlin.math.abs(angular("earth") - 0.5333f) < 0.02f)
        assertTrue(angular("mercury") > angular("venus"))
        assertTrue(angular("venus") > angular("earth"))
        assertTrue(angular("earth") > angular("mars"))
        assertTrue(angular("mars") > angular("jupiter"))
        assertTrue(angular("jupiter") > angular("saturn"))
        // 系外宿主恒星按真实轨道/半径换算，并指数压缩到可读上限内保持排序
        val wasp = StarCatalog.realAngularDiameterDeg("wasp_76b", "wasp_76b")
        val k2 = StarCatalog.realAngularDiameterDeg("k2_141b", "k2_141b")
        val hd = StarCatalog.realAngularDiameterDeg("exo_hd_189733b", "exo_hot_jupiter")
        assertTrue(wasp > hd && k2 > wasp)
        assertTrue(StarCatalog.displayAngularDeg(k2) <= StarCatalog.DISPLAY_CAP_DEG)
        assertTrue(StarCatalog.displayAngularDeg(k2) > StarCatalog.displayAngularDeg(hd))
        assertTrue(StarCatalog.displayAngularDeg(0.1f) < 0.13f)
        val venusBody = body(id = "venus-x", kind = SceneKind.VENUS_CLOUD, condition = "硫酸云", elevationDeg = 20.0)
        val venusPlan = FramePlanner.plan(
            WeatherSceneAdapter.from(venusBody, heroPalette(venusBody), epochMillis = 1_700_000_000_000L),
            QualityTier.HIGH,
        )
        assertTrue(venusPlan.cloudBankLayers.none { it.bank == WeatherPresets.BANK_CUMULONIMBUS })
        assertEquals(CloudMorph.VENUS_DECK, venusPlan.cloudMorph)
        assertTrue(venusPlan.cloudBankLayers.isEmpty())
        assertTrue(venusPlan.sunVisible)
        val marsBody = body(id = "mars-x", kind = SceneKind.MARS_TWILIGHT, condition = "水冰云", elevationDeg = 20.0)
            .copy(parentBodyId = "mars")
        val marsPlan = FramePlanner.plan(
            WeatherSceneAdapter.from(marsBody, heroPalette(marsBody), epochMillis = 1_700_000_000_000L),
            QualityTier.HIGH,
        )
        assertTrue(marsPlan.cloudBankLayers.none { it.bank == WeatherPresets.BANK_CUMULONIMBUS })
        assertTrue(marsPlan.sunAngularDeg < 0.5f)
    }

    @Test
    fun universalClimateProfileSeparatesCloudAndPrecipByBody() {
        val lava = body(id = "k2_141b", kind = SceneKind.LAVA_PLANET, condition = "岩雨", elevationDeg = 20.0)
        val lavaSpec = WeatherSceneAdapter.from(lava, heroPalette(lava), epochMillis = 1_700_000_000_000L)
        val lavaPlan = FramePlanner.plan(lavaSpec, QualityTier.HIGH)
        assertEquals(CloudMorph.ASH_PLUME, lavaPlan.cloudMorph)
        assertTrue(lavaPlan.cloudBankLayers.isEmpty())
        assertEquals(PrecipKind.ROCK_RAIN, lavaPlan.precip.kind)
        assertEquals("rock_rain", lavaPlan.overlayName)
        assertTrue(lavaPlan.illuminator.visible)

        val io = body(id = "io", kind = SceneKind.IO, condition = "SO2 霜", elevationDeg = 20.0)
        assertEquals(CloudMorph.SO2_PLUME, FramePlanner.plan(WeatherSceneAdapter.from(io, heroPalette(io), epochMillis = 1_700_000_000_000L), QualityTier.HIGH).cloudMorph)
        val trappist = body(id = "exo_trappist_1e", kind = SceneKind.EXO_ROCKY, condition = "晴", elevationDeg = 20.0)
        assertEquals(CloudMorph.EXO_HAZE, FramePlanner.plan(WeatherSceneAdapter.from(trappist, heroPalette(trappist), epochMillis = 1_700_000_000_000L), QualityTier.HIGH).cloudMorph)
        val glass = body(id = "exo_hd_189733b", kind = SceneKind.EXO_HOT_JUPITER, condition = "玻璃雨", elevationDeg = 20.0)
        val glassPlan = FramePlanner.plan(WeatherSceneAdapter.from(glass, heroPalette(glass), epochMillis = 1_700_000_000_000L), QualityTier.HIGH)
        assertEquals(PrecipKind.GLASS_RAIN, glassPlan.precip.kind)
        assertEquals("glass_rain", glassPlan.overlayName)
        assertTrue(glassPlan.cloudBankLayers.isEmpty())
        assertTrue(glassPlan.illuminator.visible)
        assertEquals(11, TransitionMask.fadeRange(0.38f, 0f).second.let { if (it > 0.38f) 11 else 0 })
        assertEquals(0f, TransitionMask.fadeRange(0.38f, 1f).second)
        assertTrue(TransitionMask.fadeRange(0.38f, 0f).first < 0.22f)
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
        for (name in listOf(
            "cloud_overcast.png", "cloud_cumulonimbus.png", "cloud_thin.png",
            "snow_atlas.png", "rain_streak.png", "noise_lut.png",
            "overlay_clear.png", "overlay_overcast.png", "overlay_snow.png", "overlay_thunder.png",
        )) {
            val file = File(dir, name)
            assertTrue("missing $name", file.isFile && file.length() > 400)
        }
        assertTrue(!File(dir, "sources_manifest.json").exists())
        val manifest = File(dir, "assets_manifest.json").readText()
        assertTrue("\"procedural\": true" in manifest)
        assertTrue("\"thirdParty\": false" in manifest)
        assertTrue("R=depth,G=light,B=density,A=coverage" in manifest)
    }

    @Test
    fun snapshotSizesKeepAspectAndShrinkOnLowTiers() {
        val (highW, highH) = sceneSnapshotSize(1080, 2340, QualityTier.HIGH)
        assertEquals(270, highW)
        assertTrue("high snapshot height=${highH}", highH in 580..590)
        val (mediumW, mediumH) = sceneSnapshotSize(1080, 2340, QualityTier.MEDIUM)
        assertEquals(highW, mediumW)
        assertEquals(highH, mediumH)
        val (liteW, liteH) = sceneSnapshotSize(1080, 2340, QualityTier.LITE)
        assertEquals(180, liteW)
        assertTrue("lite snapshot must be smaller", liteH < highH)
        val (lowW, lowH) = sceneSnapshotSize(1080, 2340, QualityTier.LOW)
        assertEquals(180, lowW)
        assertEquals(liteH, lowH)
        assertEquals(3 * 1024 * 1024, WeatherSceneSnapshotCache.DEFAULT_CARD_BYTES)
        assertEquals(5 * 1024 * 1024, WeatherSceneSnapshotCache.DEFAULT_PORTRAIT_BYTES)
        val (cardW, cardH) = cardSnapshotSize(720, 236, QualityTier.HIGH)
        assertEquals(360, cardW)
        assertEquals(118, cardH)
        val (lowCardW, lowCardH) = cardSnapshotSize(720, 236, QualityTier.LOW)
        assertEquals(240, lowCardW)
        assertTrue(lowCardH < cardH)
    }

    @Test
    fun coverCropKeepsAspectAndAnchorWithinBounds() {
        val cases = listOf(
            intArrayOf(270, 585, 720, 236), // 竖屏定格帧 → 宽幅卡片
            intArrayOf(270, 585, 360, 296), // 竖屏定格帧 → Hero
            intArrayOf(360, 118, 686, 224), // 宽幅卡片帧 → 实际卡片
            intArrayOf(4, 4, 8, 4), // 极小源
        )
        for (case in cases) {
            val srcW = case[0]
            val srcH = case[1]
            val dstW = case[2]
            val dstH = case[3]
            for (anchor in listOf(0f, 0.5f, 1f)) {
                val crop = cropRectForAspect(srcW, srcH, dstW, dstH, anchor)
                assertNotNull(crop)
                crop!!
                assertTrue(crop.left >= 0 && crop.top >= 0)
                assertTrue(crop.left + crop.width <= srcW && crop.top + crop.height <= srcH)
                assertTrue(crop.width >= 1 && crop.height >= 1)
                val srcRatio = crop.width.toFloat() / crop.height.toFloat()
                val dstRatio = dstW.toFloat() / dstH.toFloat()
                assertTrue("src=$srcRatio dst=$dstRatio", kotlin.math.abs(srcRatio - dstRatio) / dstRatio < 0.02f)
                if (anchor == 0f) assertEquals(0, crop.top)
                if (anchor == 1f) assertEquals(srcH - crop.height, crop.top)
            }
        }
        val tiny = cropRectForAspect(1, 1, 4, 2)
        assertNotNull(tiny)
        assertTrue(tiny!!.width in 1..1 && tiny.height in 1..1)
        assertNull(cropRectForAspect(0, 10, 10, 10))
        assertNull(cropRectForAspect(10, 10, 0, 10))
    }

    @Test
    fun deterministicSceneTimeIsStableWithinBucketAndSeparatesBodies() {
        val base = 1_767_196_800_000L
        val t1 = deterministicSceneTime("jupiter_044", base)
        val t2 = deterministicSceneTime("jupiter_044", base + 120_000L)
        assertEquals(t1, t2, 0.0001f)
        assertTrue(t1 in 0f..1092f)
        assertTrue(deterministicSceneTime("venus_009", base) != t1)
        assertTrue(deterministicSceneTime("jupiter_044", base + 600_000L) != t1)
    }

    private fun FramePlan.showLightning(): Boolean = lightningEnabled
}
