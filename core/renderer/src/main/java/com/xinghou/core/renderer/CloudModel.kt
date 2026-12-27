package com.xinghou.core.renderer

import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.SceneQuality

/** 体积云参数：类型、云量/密度、云层高度/厚度（相机在 0、地平线约在 1 的世界单位）、步进档位与漂移速度。 */
data class CloudParams(
    val type: Int,
    val coverage: Float,
    val density: Float,
    val altitude: Float,
    val thickness: Float,
    val steps: Int,
    val shadowSteps: Int,
    val wind: Float,
) {
    companion object {
        const val TYPE_NONE = 0
        const val TYPE_CUMULUS = 1
        const val TYPE_DUST = 2
        const val TYPE_BANDS = 3
        const val TYPE_ALPINE = 4
    }
}

/** 场景 → 云型：类地/厚大气走积云，火星与火山世界走尘云，气态天体走条带云，无大气/天体事件不走体积云。 */
fun cloudTypeFor(kind: SceneKind): Int = when (kind) {
    SceneKind.EARTH_NIGHT_CLOUD, SceneKind.VENUS_CLOUD, SceneKind.TITAN, SceneKind.EXO_ROCKY ->
        CloudParams.TYPE_CUMULUS
    SceneKind.MARS_TWILIGHT, SceneKind.IO, SceneKind.LAVA_PLANET -> CloudParams.TYPE_DUST
    SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS, SceneKind.NEPTUNE_BANDS,
    SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE, SceneKind.HOT_JUPITER -> CloudParams.TYPE_BANDS
    else -> CloudParams.TYPE_NONE
}

/** 云层步进数：动画档位共用同一预算（风格/层数不变），STATIC 为 0。 */
fun cloudStepsFor(quality: SceneQuality): Int = if (quality == SceneQuality.STATIC) 0 else 12

/** 朝太阳自阴影步数：动画档位共用同一预算，STATIC 为 0。 */
fun cloudShadowStepsFor(quality: SceneQuality): Int = if (quality == SceneQuality.STATIC) 0 else 3

/** 场景/天气/尘量/海拔/质量档 → 体积云参数纯函数；无云场景预算为 0，着色器直接跳过。 */
fun cloudParamsFor(
    kind: SceneKind,
    condition: String,
    dust: Float,
    elevationM: Double,
    quality: SceneQuality,
): CloudParams {
    val type = if (kind == SceneKind.EARTH_NIGHT_CLOUD && elevationM >= 3500.0) {
        CloudParams.TYPE_ALPINE
    } else {
        cloudTypeFor(kind)
    }
    if (type == CloudParams.TYPE_NONE) {
        return CloudParams(type, 0f, 0f, 0f, 0f, 0, 0, 0f)
    }
    val storm = when {
        condition.contains("尘暴") || condition.contains("雷") || condition.contains("暴") ||
            condition.contains("强风") || condition.contains("风暴") -> 1f
        condition.contains("雨") || condition.contains("雪") -> 0.65f
        condition.contains("云") || condition.contains("阴") || condition.contains("霾") ||
            condition.contains("雾") -> 0.45f
        condition.contains("晴") || condition.contains("明") -> 0f
        else -> 0.25f
    }
    val dustLevel = dust.coerceIn(0f, 1f)
    val coverage = when (type) {
        CloudParams.TYPE_CUMULUS -> (0.42f + storm * 0.38f + dustLevel * 0.08f).coerceIn(0.15f, 0.95f)
        CloudParams.TYPE_ALPINE -> (0.42f + storm * 0.34f).coerceIn(0.20f, 0.92f)
        CloudParams.TYPE_DUST -> (0.30f + storm * 0.32f + dustLevel * 0.28f).coerceIn(0.08f, 0.92f)
        else -> (0.46f + storm * 0.26f).coerceIn(0.20f, 0.95f)
    }
    val density = when (type) {
        CloudParams.TYPE_CUMULUS -> 0.72f + storm * 0.22f
        CloudParams.TYPE_ALPINE -> 0.58f + storm * 0.22f
        CloudParams.TYPE_DUST -> 0.50f + storm * 0.28f + dustLevel * 0.12f
        else -> 0.58f + storm * 0.18f
    }.coerceIn(0f, 1f)
    val altitude = when (type) {
        CloudParams.TYPE_CUMULUS -> 0.12f
        CloudParams.TYPE_ALPINE -> 0.04f
        CloudParams.TYPE_DUST -> 0.13f
        else -> 0.08f
    }
    val thickness = when (type) {
        CloudParams.TYPE_CUMULUS -> 0.15f
        CloudParams.TYPE_ALPINE -> 0.30f
        CloudParams.TYPE_DUST -> 0.10f
        else -> 0.14f
    }
    val wind = when (type) {
        CloudParams.TYPE_CUMULUS -> 0.45f + storm * 0.45f
        CloudParams.TYPE_ALPINE -> 0.34f + storm * 0.30f
        CloudParams.TYPE_DUST -> 0.85f + storm * 0.65f
        else -> 0.22f + storm * 0.25f
    }
    return CloudParams(
        type = type,
        coverage = coverage,
        density = density,
        altitude = altitude,
        thickness = thickness,
        steps = cloudStepsFor(quality),
        shadowSteps = cloudShadowStepsFor(quality),
        wind = wind,
    )
}
