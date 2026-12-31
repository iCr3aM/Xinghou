package com.xinghou.core.weatherscene

import com.xinghou.core.model.SceneKind

/** 把 [WeatherSceneSpec] + 档位编译为确定性 [FramePlan]：同输入同输出，便于黄金测试。 */
object FramePlanner {
    private val FULL_SCREEN_MODES = setOf(
        SceneMode.SUN,
        SceneMode.BLACK_HOLE,
        SceneMode.SUPERNOVA,
        SceneMode.MAGNETAR,
        SceneMode.GALAXY,
        SceneMode.DEEP_SEA,
    )

    fun plan(spec: WeatherSceneSpec, tier: QualityTier, seedKey: String = spec.bodyId): FramePlan {
        val sample = spec.keyframes.sample(spec.daylight, spec.twilight)
        val top = lerpArgb(spec.topArgb, sample.tintArgb, sample.tintAlpha)
        val mid = lerpArgb(spec.midArgb, sample.tintArgb, sample.tintAlpha * 0.9f)
        val bottom = lerpArgb(spec.bottomArgb, sample.tintArgb, sample.tintAlpha * 0.75f)
        val sun = lerpArgb(spec.sunArgb, sample.tintArgb, sample.tintAlpha * 0.25f)
        val haze = lerpArgb(spec.hazeArgb, sample.tintArgb, sample.tintAlpha * 0.35f)

        val useKeyCloudColors = spec.mode == SceneMode.ATMOSPHERE &&
            spec.skyVisibility != SkyVisibility.HAZE_SKY
        val cloudLight = if (useKeyCloudColors) {
            lerpArgb(sample.cloudLightArgb, sample.tintArgb, sample.tintAlpha * 0.30f)
        } else {
            lerpArgb(spec.cloudLightArgb, sample.tintArgb, (1f - spec.daylight) * 0.35f)
        }
        val cloudDark = if (useKeyCloudColors) {
            lerpArgb(sample.cloudDarkArgb, sample.tintArgb, sample.tintAlpha * 0.35f)
        } else {
            lerpArgb(spec.cloudDarkArgb, sample.tintArgb, (1f - spec.daylight) * 0.4f)
        }
        val cloudColor = lerpArgb(spec.cloudColorArgb, sample.tintArgb, sample.tintAlpha * 0.25f)

        val cloudAlphaMul = sample.cloudAlphaMul.coerceIn(0f, 1.2f)
        val morph = cloudMorphFor(spec)
        val layers = if (spec.mode in FULL_SCREEN_MODES || morph != CloudMorph.PHOTO_BANKS) {
            emptyList()
        } else {
            val recipe = when {
                // 土卫六：整片有机云霭，以高覆盖阴天云幕为主，避免出现陆相积云团块
                spec.skyVisibility == SkyVisibility.HAZE_SKY -> listOf(
                    CloudBankLayer(WeatherPresets.BANK_OVERCAST, 1.62f, -0.05f, 0.96f, 0.50f, 0.005f),
                    CloudBankLayer(WeatherPresets.BANK_THIN, 1.44f, 0.05f, 0.40f, 0.46f, 0.007f),
                )
                // 火星：稀薄水冰云，以柔薄高空云丝与淡霾为主，避免厚重积云块面
                spec.kind == SceneKind.MARS_TWILIGHT -> listOf(
                    CloudBankLayer(WeatherPresets.BANK_THIN, 1.55f, -0.04f, 0.50f, 0.50f, 0.008f),
                    CloudBankLayer(WeatherPresets.BANK_OVERCAST, 1.42f, 0.04f, 0.28f, 0.46f, 0.005f),
                )
                else -> WeatherPresets.cloudBankLayersFor(spec.preset, tier)
            }
            recipe.take(WeatherPresets.bankLimit(tier)).map { layer ->
                layer.copy(alpha = (layer.alpha * cloudAlphaMul).coerceIn(0f, 1f))
            }
        }

        val material = WeatherPresets.precipFor(spec.preset, spec.phenomena, tier)
        val wind = spec.crosswindMps
        val precip = if (wind != null && spec.kind == SceneKind.EARTH_NIGHT_CLOUD && material.kind != PrecipKind.NONE) {
            val limit = if (material.kind == PrecipKind.SNOW) 0.48f else 0.28f
            material.copy(windSlope = limit * kotlin.math.tanh(wind / 9f))
        } else material
        val lightning = tier.allowLightning && spec.phenomena.lightning > 0.01f
        val illum = if (spec.illuminator.kind != IlluminatorKind.NONE || !spec.sunVisible) {
            spec.illuminator
        } else {
            IlluminatorSpec(
                kind = IlluminatorKind.SUN,
                visible = spec.sunVisible,
                angularDeg = spec.sunAngularDeg,
                realAngularDeg = spec.sunAngularDeg,
                colorArgb = spec.sunArgb,
                intensity = 1f,
                halo = 1f,
                x = spec.sunX,
                y = spec.sunY,
            )
        }
        return FramePlan(
            bodyId = spec.bodyId,
            preset = spec.preset,
            tier = tier,
            mode = spec.mode,
            deckStyle = spec.deckStyle,
            topArgb = top,
            midArgb = mid,
            bottomArgb = bottom,
            contentTopArgb = spec.contentTopArgb,
            contentMidArgb = spec.contentMidArgb,
            contentBottomArgb = spec.contentBottomArgb,
            sunArgb = sun,
            hazeArgb = haze,
            cloudLightArgb = cloudLight,
            cloudDarkArgb = cloudDark,
            cloudColorArgb = cloudColor,
            sunX = spec.sunX,
            sunY = spec.sunY,
            sunAngularDeg = spec.sunAngularDeg,
            moonX = spec.moonX,
            moonY = spec.moonY,
            daylight = spec.daylight,
            twilight = spec.twilight,
            night = spec.night,
            starIntensity = spec.starIntensity.coerceIn(0f, 1f),
            scintillation = spec.scintillation,
            hazeDensity = if (spec.mode == SceneMode.ATMOSPHERE) {
                (spec.hazeDensity * 0.7f + sample.hazeAlpha * 0.45f).coerceIn(0f, 1.4f)
            } else 0f,
            dust = spec.dust,
            exposure = (spec.exposure * sample.exposure).coerceIn(0.55f, 1.25f),
            spin = spec.spin,
            moonPhase = spec.moonPhase,
            earthshine = spec.earthshine,
            phenomena = spec.phenomena,
            cloudBankLayers = layers,
            cloudCover = cloudCoverFor(spec.preset),
            skyVisibility = spec.skyVisibility,
            showMoon = spec.showMoon,
            sunVisible = spec.sunVisible,
            precip = precip,
            fogSteps = tier.fogSteps,
            lightningEnabled = lightning,
            animated = tier.animated,
            overlayName = overlayNameFor(spec, if (tier == QualityTier.STATIC) {
                // 静态不运行粒子，但仍需选取正确的降水材质。
                WeatherPresets.precipFor(spec.preset, spec.phenomena, QualityTier.LITE)
            } else precip),
            illuminator = illum,
            cloudMorph = morph,
        )
    }

    /** 云型按天体气候类型显式分流：真实云图只服务地球类/火星/土卫六，其余走专属程序化云系。 */
    fun cloudMorphFor(spec: WeatherSceneSpec): Int = when {
        spec.mode in FULL_SCREEN_MODES || spec.skyVisibility == SkyVisibility.GAS_OPAQUE ||
            spec.skyVisibility == SkyVisibility.EMISSIVE -> CloudMorph.NONE
        spec.kind == SceneKind.LAVA_PLANET -> CloudMorph.ASH_PLUME
        spec.kind == SceneKind.IO -> CloudMorph.SO2_PLUME
        spec.kind == SceneKind.VENUS_CLOUD -> CloudMorph.VENUS_DECK
        spec.skyVisibility == SkyVisibility.AIRLESS -> CloudMorph.NONE
        spec.kind == SceneKind.EXO_ROCKY -> CloudMorph.EXO_HAZE
        else -> CloudMorph.PHOTO_BANKS
    }

    /** 静态回退图名与主路径云型/降水材质一致，避免玻璃雨等 exotic 场景回退成地球雨天图。 */
    fun overlayNameFor(spec: WeatherSceneSpec, precip: PrecipPlan): String = when (precip.kind) {
        PrecipKind.GLASS_RAIN -> "glass_rain"
        PrecipKind.ROCK_RAIN -> "rock_rain"
        PrecipKind.IRON_RAIN -> "iron_rain"
        PrecipKind.METHANE_RAIN -> "methane_rain"
        else -> when (spec.kind) {
            SceneKind.LAVA_PLANET -> "ash"
            SceneKind.IO -> "so2"
            SceneKind.EXO_ROCKY -> "exo_haze"
            else -> spec.preset.overlayName
        }
    }

    /** 极简真实配色的云幕覆盖度：只决定天空云幕浓淡，不再生成独立云团切片。 */
    fun cloudCoverFor(preset: WeatherPreset): Float = when (preset) {
        WeatherPreset.CLEAR_DAY -> 0.16f
        WeatherPreset.CLEAR_NIGHT -> 0f
        WeatherPreset.PARTLY -> 0.38f
        WeatherPreset.CLOUDY -> 0.58f
        WeatherPreset.OVERCAST -> 0.82f
        WeatherPreset.FOG -> 0.55f
        WeatherPreset.HAZE -> 0.40f
        WeatherPreset.DUST -> 0.55f
        WeatherPreset.RAIN_LIGHT -> 0.62f
        WeatherPreset.RAIN_MID -> 0.72f
        WeatherPreset.RAIN_HEAVY -> 0.82f
        WeatherPreset.THUNDER -> 0.90f
        WeatherPreset.SNOW_LIGHT -> 0.60f
        WeatherPreset.SNOW_MID -> 0.70f
        WeatherPreset.SNOW_HEAVY -> 0.80f
        WeatherPreset.BLIZZARD -> 0.88f
        WeatherPreset.EXOTIC -> 0.30f
    }
}
