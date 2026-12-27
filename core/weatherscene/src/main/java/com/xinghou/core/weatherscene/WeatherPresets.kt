package com.xinghou.core.weatherscene

import kotlin.math.max

/** 天气预设的时段关键帧表与云布局生成：固定种子、无随机源依赖，跨设备与档位可复现。 */
object WeatherPresets {
    private const val NIGHT_TINT = 0xFF0A1020.toInt()
    private const val WARM_TINT = 0xFFC98252.toInt()

    private data class KeyframeSpec(
        val dayLight: Int,
        val dayDark: Int,
        val nightLight: Int,
        val nightDark: Int,
        val dayCloudAlpha: Float,
        val nightCloudAlpha: Float,
        val dayHaze: Float,
        val nightHaze: Float,
        val daySun: Float,
        val nightStar: Float,
        val dayExposure: Float,
    )

    private fun specFor(preset: WeatherPreset): KeyframeSpec = when (preset) {
        WeatherPreset.CLEAR_DAY -> KeyframeSpec(0xFFF7FAFF.toInt(), 0xFFC6D4E8.toInt(), 0xFF7C8DA8.toInt(), 0xFF3E4A60.toInt(), 1f, 0.55f, 0.12f, 0.18f, 1f, 0.85f, 1.0f)
        WeatherPreset.CLEAR_NIGHT -> KeyframeSpec(0xFFF7FAFF.toInt(), 0xFFC6D4E8.toInt(), 0xFF7C8DA8.toInt(), 0xFF3E4A60.toInt(), 1f, 0.55f, 0.12f, 0.18f, 1f, 1f, 1.0f)
        WeatherPreset.PARTLY -> KeyframeSpec(0xFFE4ECF8.toInt(), 0xFF8898B2.toInt(), 0xFF687792.toInt(), 0xFF323C50.toInt(), 0.82f, 0.66f, 0.2f, 0.25f, 0.85f, 0.5f, 0.98f)
        WeatherPreset.CLOUDY -> KeyframeSpec(0xFFD5DFEE.toInt(), 0xFF6E7D98.toInt(), 0xFF5A6984.toInt(), 0xFF2C3547.toInt(), 0.86f, 0.76f, 0.3f, 0.35f, 0.65f, 0.25f, 0.96f)
        WeatherPreset.OVERCAST -> KeyframeSpec(0xFFB4C0D2.toInt(), 0xFF566278.toInt(), 0xFF8C9BB4.toInt(), 0xFF4E5C74.toInt(), 0.90f, 0.84f, 0.45f, 0.5f, 0.45f, 0.1f, 0.93f)
        WeatherPreset.FOG -> KeyframeSpec(0xFFC2CCD8.toInt(), 0xFF7E8A9C.toInt(), 0xFF909EB4.toInt(), 0xFF58647A.toInt(), 0.78f, 0.72f, 0.9f, 0.82f, 0.35f, 0.12f, 0.95f)
        WeatherPreset.HAZE -> KeyframeSpec(0xFFCFBC9E.toInt(), 0xFF81705A.toInt(), 0xFF786A58.toInt(), 0xFF423A32.toInt(), 0.68f, 0.64f, 0.9f, 0.78f, 0.4f, 0.15f, 0.94f)
        WeatherPreset.DUST -> KeyframeSpec(0xFFD9A870.toInt(), 0xFF844F28.toInt(), 0xFF8A6038.toInt(), 0xFF4A3020.toInt(), 0.78f, 0.74f, 1.0f, 0.9f, 0.45f, 0.12f, 0.95f)
        WeatherPreset.RAIN_LIGHT -> KeyframeSpec(0xFFAEBACC.toInt(), 0xFF485468.toInt(), 0xFF8E9DB6.toInt(), 0xFF4E5C76.toInt(), 0.86f, 0.86f, 0.5f, 0.55f, 0.4f, 0.12f, 0.92f)
        WeatherPreset.RAIN_MID -> KeyframeSpec(0xFFA2AFC2.toInt(), 0xFF3E4A5E.toInt(), 0xFF8493AC.toInt(), 0xFF465470.toInt(), 0.88f, 0.88f, 0.6f, 0.65f, 0.32f, 0.08f, 0.9f)
        WeatherPreset.RAIN_HEAVY -> KeyframeSpec(0xFF8D9AB0.toInt(), 0xFF303A4C.toInt(), 0xFF7A89A2.toInt(), 0xFF3E4C66.toInt(), 0.92f, 0.90f, 0.7f, 0.75f, 0.26f, 0.05f, 0.88f)
        WeatherPreset.THUNDER -> KeyframeSpec(0xFF8490A4.toInt(), 0xFF293244.toInt(), 0xFF72809A.toInt(), 0xFF34425C.toInt(), 0.94f, 0.90f, 0.78f, 0.8f, 0.22f, 0.04f, 0.86f)
        WeatherPreset.SNOW_LIGHT -> KeyframeSpec(0xFFDCE6F5.toInt(), 0xFF8898B0.toInt(), 0xFFB0BFD4.toInt(), 0xFF6A7890.toInt(), 0.78f, 0.78f, 0.45f, 0.5f, 0.45f, 0.3f, 0.96f)
        WeatherPreset.SNOW_MID -> KeyframeSpec(0xFFCBD8EC.toInt(), 0xFF70809A.toInt(), 0xFFA6B5CC.toInt(), 0xFF606E88.toInt(), 0.82f, 0.80f, 0.55f, 0.6f, 0.38f, 0.22f, 0.95f)
        WeatherPreset.SNOW_HEAVY -> KeyframeSpec(0xFFB9C7DD.toInt(), 0xFF5C6B84.toInt(), 0xFF9EADC4.toInt(), 0xFF5A6880.toInt(), 0.86f, 0.82f, 0.65f, 0.7f, 0.32f, 0.15f, 0.94f)
        WeatherPreset.BLIZZARD -> KeyframeSpec(0xFFA9B8CF.toInt(), 0xFF4E5C74.toInt(), 0xFF94A3BA.toInt(), 0xFF52607A.toInt(), 0.90f, 0.84f, 0.78f, 0.82f, 0.26f, 0.1f, 0.92f)
        WeatherPreset.EXOTIC -> KeyframeSpec(0xFFE4ECFA.toInt(), 0xFF8C9AB2.toInt(), 0xFF6A7890.toInt(), 0xFF323C50.toInt(), 1f, 0.8f, 0.25f, 0.3f, 0.6f, 0.45f, 0.97f)
    }

    fun keyframesFor(preset: WeatherPreset): WeatherKeyframes {
        val s = specFor(preset)
        val day = TimeKeyframe(
            tintArgb = 0xFF000000.toInt(),
            tintAlpha = 0f,
            cloudLightArgb = s.dayLight,
            cloudDarkArgb = s.dayDark,
            cloudAlphaMul = s.dayCloudAlpha,
            hazeAlpha = s.dayHaze,
            sunAlpha = s.daySun,
            starAlpha = 0f,
            exposure = s.dayExposure,
        )
        val night = TimeKeyframe(
            tintArgb = NIGHT_TINT,
            tintAlpha = 0.52f,
            cloudLightArgb = s.nightLight,
            cloudDarkArgb = s.nightDark,
            cloudAlphaMul = s.nightCloudAlpha,
            hazeAlpha = s.nightHaze,
            sunAlpha = s.daySun * 0.42f,
            starAlpha = s.nightStar,
            exposure = s.dayExposure * 0.86f,
        )
        val warmBase = lerpTime(night, day, 0.5f)
        val warm = warmBase.copy(
            tintArgb = WARM_TINT,
            tintAlpha = 0.28f,
            sunAlpha = max(0.55f, s.daySun * 0.8f),
            starAlpha = s.nightStar * 0.35f,
            exposure = (s.dayExposure + 0.02f).coerceAtMost(1.05f),
        )
        return WeatherKeyframes(night = night, dawn = warm, day = day, dusk = warm)
    }

    /** 确定性伪随机：固定种子序列，跨 JVM/ART 结果一致（不依赖 java.util.Random 实现细节）。 */
    private class Lcg(seed: Long) {
        private var state: Long = seed xor 0x9E3779B97F4A7C15uL.toLong()

        fun nextFloat(): Float {
            state = state * 6364136223846793005L + 1442695040888963407L
            return ((state ushr 40) and 0xFFFFFFL).toFloat() / 0x1000000.toFloat()
        }

        fun nextInt(bound: Int): Int = if (bound <= 1) 0 else (nextFloat() * bound).toInt().coerceIn(0, bound - 1)
    }

    internal fun seedOf(text: String): Long {
        var hash = -3750763034362895579L
        for (ch in text) {
            hash = hash xor ch.code.toLong()
            hash *= 1099511628211L
        }
        return hash
    }

    const val BANK_OVERCAST: Int = 0
    const val BANK_CUMULONIMBUS: Int = 1
    const val BANK_THIN: Int = 2

    fun bankLimit(tier: QualityTier): Int = when (tier) {
        QualityTier.HIGH -> 3
        QualityTier.MEDIUM -> 2
        QualityTier.LOW -> 2
        QualityTier.LITE -> 1
        QualityTier.STATIC -> 0
    }

    /** 天气 → 三张真实云型主图的分层配方（后层在前，保证半透明叠放层次）。 */
    fun cloudBankRecipe(preset: WeatherPreset): List<CloudBankLayer> = when (preset) {
        WeatherPreset.CLEAR_DAY -> listOf(CloudBankLayer(BANK_THIN, 1.44f, -0.04f, 0.34f, 0.48f, 0.010f))
        WeatherPreset.CLEAR_NIGHT -> listOf(CloudBankLayer(BANK_THIN, 1.44f, -0.04f, 0.16f, 0.48f, 0.008f))
        WeatherPreset.PARTLY -> listOf(
            CloudBankLayer(BANK_THIN, 1.40f, -0.03f, 0.55f, 0.50f, 0.009f),
            CloudBankLayer(BANK_CUMULONIMBUS, 1.32f, 0.02f, 0.52f, 0.44f, 0.007f),
        )
        WeatherPreset.CLOUDY -> listOf(
            CloudBankLayer(BANK_THIN, 1.40f, -0.03f, 0.50f, 0.50f, 0.009f),
            CloudBankLayer(BANK_CUMULONIMBUS, 1.38f, 0.00f, 0.72f, 0.44f, 0.007f),
        )
        WeatherPreset.OVERCAST -> listOf(
            CloudBankLayer(BANK_OVERCAST, 1.50f, -0.04f, 0.95f, 0.50f, 0.006f),
            CloudBankLayer(BANK_OVERCAST, 1.26f, 0.10f, 0.55f, 0.46f, 0.009f),
        )
        WeatherPreset.FOG -> listOf(
            CloudBankLayer(BANK_OVERCAST, 1.36f, 0.02f, 0.55f, 0.50f, 0.005f),
            CloudBankLayer(BANK_THIN, 1.24f, 0.12f, 0.35f, 0.46f, 0.007f),
        )
        WeatherPreset.HAZE -> listOf(
            CloudBankLayer(BANK_THIN, 1.32f, -0.02f, 0.45f, 0.50f, 0.008f),
            CloudBankLayer(BANK_OVERCAST, 1.28f, 0.06f, 0.35f, 0.46f, 0.006f),
        )
        WeatherPreset.DUST -> listOf(CloudBankLayer(BANK_OVERCAST, 1.30f, 0.02f, 0.55f, 0.50f, 0.006f))
        WeatherPreset.RAIN_LIGHT -> listOf(
            CloudBankLayer(BANK_OVERCAST, 1.46f, -0.04f, 0.82f, 0.50f, 0.006f),
            CloudBankLayer(BANK_CUMULONIMBUS, 1.28f, 0.05f, 0.38f, 0.44f, 0.007f),
        )
        WeatherPreset.RAIN_MID -> listOf(
            CloudBankLayer(BANK_OVERCAST, 1.48f, -0.04f, 0.90f, 0.50f, 0.006f),
            CloudBankLayer(BANK_CUMULONIMBUS, 1.32f, 0.05f, 0.55f, 0.44f, 0.007f),
        )
        WeatherPreset.RAIN_HEAVY -> listOf(
            CloudBankLayer(BANK_OVERCAST, 1.50f, -0.04f, 0.92f, 0.50f, 0.006f),
            CloudBankLayer(BANK_CUMULONIMBUS, 1.40f, 0.00f, 0.78f, 0.44f, 0.007f),
        )
        WeatherPreset.THUNDER -> listOf(
            CloudBankLayer(BANK_OVERCAST, 1.52f, -0.04f, 0.90f, 0.50f, 0.006f),
            CloudBankLayer(BANK_CUMULONIMBUS, 1.46f, -0.02f, 0.95f, 0.44f, 0.007f),
        )
        WeatherPreset.SNOW_LIGHT -> listOf(
            CloudBankLayer(BANK_OVERCAST, 1.44f, -0.04f, 0.72f, 0.50f, 0.006f),
            CloudBankLayer(BANK_THIN, 1.26f, 0.08f, 0.35f, 0.46f, 0.008f),
        )
        WeatherPreset.SNOW_MID -> listOf(
            CloudBankLayer(BANK_OVERCAST, 1.48f, -0.04f, 0.82f, 0.50f, 0.006f),
            CloudBankLayer(BANK_THIN, 1.25f, 0.10f, 0.25f, 0.46f, 0.008f),
        )
        WeatherPreset.SNOW_HEAVY -> listOf(
            CloudBankLayer(BANK_OVERCAST, 1.50f, -0.04f, 0.90f, 0.50f, 0.006f),
            CloudBankLayer(BANK_OVERCAST, 1.28f, 0.10f, 0.45f, 0.46f, 0.009f),
        )
        WeatherPreset.BLIZZARD -> listOf(
            CloudBankLayer(BANK_OVERCAST, 1.54f, -0.04f, 0.95f, 0.50f, 0.006f),
            CloudBankLayer(BANK_CUMULONIMBUS, 1.42f, 0.02f, 0.55f, 0.44f, 0.007f),
        )
        WeatherPreset.EXOTIC -> listOf(
            CloudBankLayer(BANK_THIN, 1.30f, -0.02f, 0.40f, 0.50f, 0.009f),
            CloudBankLayer(BANK_OVERCAST, 1.26f, 0.05f, 0.30f, 0.46f, 0.006f),
        )
    }

    fun cloudBankLayersFor(preset: WeatherPreset, tier: QualityTier): List<CloudBankLayer> {
        val limit = bankLimit(tier)
        if (limit <= 0) return emptyList()
        return cloudBankRecipe(preset).take(limit)
    }

    fun precipFor(preset: WeatherPreset, phenomena: com.xinghou.core.scene.ScenePhenomena, tier: QualityTier): PrecipPlan {
        if (tier == QualityTier.STATIC) return PrecipPlan.None
        val kind: PrecipKind
        val intensity: Float
        when {
            phenomena.glassRain > 0.01f -> { kind = PrecipKind.GLASS_RAIN; intensity = 0.7f }
            phenomena.ironRain > 0.01f -> { kind = PrecipKind.IRON_RAIN; intensity = 0.75f }
            phenomena.rockRain > 0.01f -> { kind = PrecipKind.ROCK_RAIN; intensity = 0.8f }
            phenomena.methaneRain > 0.01f -> { kind = PrecipKind.METHANE_RAIN; intensity = 0.6f }
            phenomena.snowHeaviness > 0.01f -> { kind = PrecipKind.SNOW; intensity = phenomena.snowHeaviness.coerceIn(0.15f, 1f) }
            phenomena.rainHeaviness > 0.01f -> { kind = PrecipKind.RAIN; intensity = phenomena.rainHeaviness.coerceIn(0.15f, 1f) }
            preset == WeatherPreset.SNOW_LIGHT -> { kind = PrecipKind.SNOW; intensity = 0.25f }
            preset == WeatherPreset.SNOW_MID -> { kind = PrecipKind.SNOW; intensity = 0.6f }
            preset == WeatherPreset.SNOW_HEAVY -> { kind = PrecipKind.SNOW; intensity = 0.85f }
            preset == WeatherPreset.BLIZZARD -> { kind = PrecipKind.SNOW; intensity = 1f }
            preset == WeatherPreset.RAIN_LIGHT -> { kind = PrecipKind.RAIN; intensity = 0.25f }
            preset == WeatherPreset.RAIN_MID -> { kind = PrecipKind.RAIN; intensity = 0.55f }
            preset == WeatherPreset.RAIN_HEAVY || preset == WeatherPreset.THUNDER -> { kind = PrecipKind.RAIN; intensity = 0.95f }
            else -> { kind = PrecipKind.NONE; intensity = 0f }
        }
        if (kind == PrecipKind.NONE) return PrecipPlan.None
        val layers = when (kind) {
            PrecipKind.SNOW -> tier.snowLayers
            PrecipKind.RAIN -> tier.rainLayers
            else -> minOf(tier.rainLayers, 3).coerceAtLeast(1)
        }.coerceAtLeast(0)
        val slope = when (kind) {
            PrecipKind.SNOW -> 0.14f + 0.12f * intensity
            PrecipKind.RAIN -> 0.08f + 0.10f * intensity
            else -> 0.20f
        }
        val color = when (kind) {
            PrecipKind.SNOW -> 0xFFF4F8FF.toInt()
            PrecipKind.RAIN -> 0xFFC2D4EC.toInt()
            PrecipKind.METHANE_RAIN -> 0xFFD8B870.toInt()
            PrecipKind.IRON_RAIN -> 0xFFEBE0C8.toInt()
            PrecipKind.ROCK_RAIN -> 0xFFFF9A40.toInt()
            PrecipKind.GLASS_RAIN -> 0xFF9AD8FF.toInt()
            PrecipKind.NONE -> 0xFFFFFFFF.toInt()
        }
        return PrecipPlan(kind = kind, intensity = intensity, layers = layers, windSlope = slope, colorArgb = color)
    }

    const val CLOUD_SPRITE_COUNT: Int = 8
    const val CLOUD_SPRITE_COLUMNS: Int = 4
    const val CLOUD_SPRITE_ROWS: Int = 2
}
