package com.xinghou.core.renderer

import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.rainHeavinessFor
import com.xinghou.core.scene.snowHeavinessFor

/** 粒子参数：类型、数量、下落速度（屏高/秒）、横风、点尺寸（px@900 高）、不透明度与颜色。 */
data class ParticleParams(
    val type: Int,
    val count: Int,
    val speed: Float,
    val wind: Float,
    val size: Float,
    val opacity: Float,
    val colorArgb: Int,
) {
    companion object {
        const val TYPE_NONE = 0
        const val TYPE_RAIN = 1
        const val TYPE_SNOW = 2
        const val TYPE_DUST = 3
    }
}

/** 天气条件 → 粒子类型：雪、雨（含铁雨/甲烷雨）、尘/沙/霾，其余无粒子；星空由天空 pass 承担。 */
fun particleTypeFor(condition: String): Int = when {
    condition.contains("雪") -> ParticleParams.TYPE_SNOW
    condition.contains("雨") || condition.contains("雷") -> ParticleParams.TYPE_RAIN
    condition.contains("尘暴") || condition.contains("扬尘") || condition.contains("高尘") ||
        condition.contains("沙") || condition.contains("霾") || condition.contains("尘") -> ParticleParams.TYPE_DUST
    else -> ParticleParams.TYPE_NONE
}

/** 粒子数量：动画档位共用完整密度（风格一致，低档只降采样），STATIC 为 0。 */
fun particleCountFor(type: Int, quality: SceneQuality): Int {
    if (type == ParticleParams.TYPE_NONE) return 0
    val base = when (type) {
        ParticleParams.TYPE_RAIN -> 720
        ParticleParams.TYPE_SNOW -> 520
        else -> 360
    }
    if (quality == SceneQuality.STATIC) return 0
    return base
}

private val GAS_GIANT_DECK_KINDS = setOf(
    SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS, SceneKind.NEPTUNE_BANDS,
)

/** 场景/天气/质量档 → 粒子参数纯函数；无粒子或 STATIC 时数量为 0，渲染器直接跳过。 */
fun particleParamsFor(kind: SceneKind, condition: String, quality: SceneQuality): ParticleParams {
    // 金星硫酸云大气无降水粒子（酸雨条件也不生成雨滴）；
    // 气态巨行星云顶的氨云雷暴/极区甲烷霾由 DECK 与 AGSL 云层表现，不叠加地球式雨滴/尘粒。
    if (kind == SceneKind.VENUS_CLOUD || kind in GAS_GIANT_DECK_KINDS) {
        return ParticleParams(ParticleParams.TYPE_NONE, 0, 0f, 0f, 0f, 0f, 0xFFFFFFFF.toInt())
    }
    val type = particleTypeFor(condition)
    val count = particleCountFor(type, quality)
    if (type == ParticleParams.TYPE_NONE || count <= 0) {
        return ParticleParams(type, 0, 0f, 0f, 0f, 0f, 0xFFFFFFFF.toInt())
    }
    val rainHeavy = if (kind == SceneKind.EARTH_NIGHT_CLOUD) rainHeavinessFor(condition) else 0f
    val snowHeavy = if (kind == SceneKind.EARTH_NIGHT_CLOUD) snowHeavinessFor(condition) else 0f
    val intensity = when {
        type == ParticleParams.TYPE_RAIN && rainHeavy > 0f -> 0.68f + 0.32f * rainHeavy
        type == ParticleParams.TYPE_SNOW && snowHeavy > 0f -> 0.55f + 0.45f * snowHeavy
        condition.contains("暴") || condition.contains("雷") || condition.contains("强风") -> 1f
        condition.contains("尘") || condition.contains("沙") || condition.contains("霾") -> 0.75f
        else -> 0.70f
    }
    return when (type) {
        ParticleParams.TYPE_RAIN -> ParticleParams(
            type = type,
            count = count,
            speed = 1.25f + 0.35f * intensity,
            wind = 0.18f + 0.12f * intensity,
            size = 16f,
            opacity = (0.55f + 0.20f * intensity).coerceAtMost(1f),
            colorArgb = when {
                condition.contains("铁") -> 0xFFF4C28A.toInt()
                condition.contains("岩雨") || condition.contains("熔岩") -> 0xFFFF9A3E.toInt()
                condition.contains("甲烷") -> 0xFFE8C070.toInt()
                else -> 0xFFC2D8EC.toInt()
            },
        )
        ParticleParams.TYPE_SNOW -> ParticleParams(
            type = type,
            count = count,
            speed = 0.26f + 0.10f * intensity,
            // 雪以竖向飘落为主，仅保留极轻横风，避免整体横移观感
            wind = 0.025f + 0.015f * intensity,
            size = 7.5f,
            opacity = (0.70f + 0.20f * intensity).coerceAtMost(1f),
            colorArgb = 0xFFEAF2FC.toInt(),
        )
        else -> ParticleParams(
            type = type,
            count = count,
            speed = 0.07f + 0.04f * intensity,
            wind = 0.30f + 0.20f * intensity,
            size = 7f,
            opacity = (0.42f + 0.16f * intensity).coerceAtMost(1f),
            colorArgb = if (kind == SceneKind.TITAN) 0xFFE2B27A.toInt() else 0xFFD9BC96.toInt(),
        )
    }
}
