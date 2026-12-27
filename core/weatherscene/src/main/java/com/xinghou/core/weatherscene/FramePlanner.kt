package com.xinghou.core.weatherscene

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

        val useKeyCloudColors = spec.mode == SceneMode.ATMOSPHERE || spec.mode == SceneMode.AIRLESS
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

        val budget = tier.maxCloudLayers
        val rawLayout = if (spec.mode in FULL_SCREEN_MODES || budget <= 0) {
            emptyList()
        } else {
            WeatherPresets.cloudLayoutsFor(spec.preset, seedKey)
        }
        val selected = WeatherPresets.selectCloudLayers(rawLayout, budget)
        val cloudAlphaMul = sample.cloudAlphaMul.coerceIn(0f, 1.2f)
        val layers = selected.map { layer ->
            layer.copy(alpha = (layer.alpha * cloudAlphaMul).coerceIn(0f, 1f))
        }

        val precip = WeatherPresets.precipFor(spec.preset, spec.phenomena, tier)
        val lightning = tier.allowLightning && spec.phenomena.lightning > 0.01f
        return FramePlan(
            bodyId = spec.bodyId,
            preset = spec.preset,
            tier = tier,
            mode = spec.mode,
            deckStyle = spec.deckStyle,
            topArgb = top,
            midArgb = mid,
            bottomArgb = bottom,
            sunArgb = sun,
            hazeArgb = haze,
            cloudLightArgb = cloudLight,
            cloudDarkArgb = cloudDark,
            cloudColorArgb = cloudColor,
            sunX = spec.sunX,
            sunY = spec.sunY,
            moonX = spec.moonX,
            moonY = spec.moonY,
            daylight = spec.daylight,
            twilight = spec.twilight,
            night = spec.night,
            starIntensity = spec.starIntensity.coerceIn(0f, 1f),
            hazeDensity = (spec.hazeDensity * 0.7f + sample.hazeAlpha * 0.45f).coerceIn(0f, 1.4f),
            dust = spec.dust,
            exposure = (spec.exposure * sample.exposure).coerceIn(0.55f, 1.25f),
            spin = spec.spin,
            moonPhase = spec.moonPhase,
            earthshine = spec.earthshine,
            phenomena = spec.phenomena,
            cloudLayers = layers,
            precip = precip,
            fogSteps = tier.fogSteps,
            lightningEnabled = lightning,
            animated = tier.animated,
            overlayName = spec.preset.overlayName,
        )
    }
}
