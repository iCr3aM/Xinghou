package com.xinghou.core.renderer

import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.tier

/** 气雾参数：密度、米氏散射与漂移速度；仅描述大气/天气能见度，不包含任何地形或地表。 */
data class FogParams(
    val density: Float,
    val mie: Float,
    val driftSpeed: Float,
)

/** GLES 渲染输入：气雾/云/粒子与后期层数；不包含地形/地表。 */
data class SceneGpuParams(
    val fog: FogParams,
    val cloud: CloudParams,
    val particle: ParticleParams,
    val detailLayers: Int,
)

fun fogParamsFor(kind: SceneKind, condition: String, dust: Float, elevationM: Double): FogParams {
    val weather = when {
        condition.contains("尘暴") || condition.contains("高尘") || condition.contains("扬尘") -> 0.70f
        condition.contains("雨") || condition.contains("雪") || condition.contains("霾") || condition.contains("雾") -> 0.55f
        condition.contains("云") -> 0.35f
        else -> 0.18f
    }
    val density = when (kind) {
        SceneKind.MOON_NIGHT, SceneKind.MERCURY_SOLAR, SceneKind.PLUTO_ICE, SceneKind.ENCELADUS,
        SceneKind.SUN_PHOTOSPHERE, SceneKind.BLACK_HOLE, SceneKind.SUPERNOVA_REMNANT,
        SceneKind.SUPERNOVA_PROGENITOR, SceneKind.MAGNETAR, SceneKind.GALAXY, SceneKind.DEEP_SEA -> 0f
        SceneKind.VENUS_CLOUD -> (0.55f + weather * 0.25f).coerceIn(0f, 1f)
        SceneKind.TITAN -> (0.45f + weather * 0.35f).coerceIn(0f, 1f)
        SceneKind.LAVA_PLANET -> (0.30f + weather * 0.25f).coerceIn(0f, 1f)
        SceneKind.IO -> (0.22f + weather * 0.20f).coerceIn(0f, 1f)
        SceneKind.EARTH_NIGHT_CLOUD -> if (elevationM >= 3500.0) {
            (0.08f + weather * 0.16f).coerceIn(0f, 1f)
        } else {
            (0.20f + weather * 0.32f).coerceIn(0f, 1f)
        }
        else -> (0.22f + dust * 0.50f + weather * 0.35f).coerceIn(0f, 1f)
    }
    return FogParams(density = density, mie = 0.55f + dust * 0.35f, driftSpeed = 0.35f + weather * 0.5f)
}

fun sceneGpuParamsFor(
    kind: SceneKind,
    condition: String,
    elevationM: Double,
    dust: Float,
    quality: SceneQuality,
): SceneGpuParams = SceneGpuParams(
    fog = fogParamsFor(kind, condition, dust, elevationM),
    cloud = cloudParamsFor(kind, condition, dust, elevationM, quality),
    particle = particleParamsFor(kind, condition, quality),
    detailLayers = quality.tier().layerCount.coerceAtLeast(1),
)
