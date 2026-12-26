package com.xinghou.core.renderer

import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.tier

/** 地形/山脊参数：模式、强度、地平线位置、视差深度与雪线。 */
data class TerrainParams(
    val mode: Int,
    val ridgeStrength: Float,
    val horizonY: Float,
    val parallax: Float,
    val snowLine: Float,
)

/** 气雾参数：高度雾密度、Mie 强度与漂移速度。 */
data class FogParams(
    val density: Float,
    val mie: Float,
    val driftSpeed: Float,
)

/** C2/C3/C4 GPU 场景参数：地形 + 气雾 + 体积云 + 粒子 + 质量档细节层数。 */
data class SceneGpuParams(
    val terrain: TerrainParams,
    val fog: FogParams,
    val cloud: CloudParams,
    val particle: ParticleParams,
    val detailLayers: Int,
) {
    companion object {
        const val TERRAIN_NONE = 0
        const val TERRAIN_ALPINE = 1
        const val TERRAIN_MARS_DUNE = 2
        const val TERRAIN_AIRLESS_CRATER = 3
        const val TERRAIN_CLOUD_DECK = 4
        const val TERRAIN_GENERIC_RIDGE = 5
        const val TERRAIN_ICE_PLAIN = 6
        const val TERRAIN_LAVA = 7
        const val TERRAIN_IO_SULFUR = 8
        const val TERRAIN_TITAN_LAKE = 9
    }
}

/** 场景 → 地形模式：高海拔雪山 / 火星沙丘 / 无大气陨坑 / 气态云海 / 通用远山 / 冰原 / 熔岩 / 硫磺羽流 / 甲烷湖 / 无地形。 */
fun terrainModeFor(kind: SceneKind, elevationM: Double): Int = when (kind) {
    SceneKind.EARTH_NIGHT_CLOUD ->
        if (elevationM >= 3500.0) SceneGpuParams.TERRAIN_ALPINE else SceneGpuParams.TERRAIN_GENERIC_RIDGE
    SceneKind.MARS_TWILIGHT -> SceneGpuParams.TERRAIN_MARS_DUNE
    SceneKind.MOON_NIGHT, SceneKind.MERCURY_SOLAR -> SceneGpuParams.TERRAIN_AIRLESS_CRATER
    SceneKind.PLUTO_ICE, SceneKind.ENCELADUS -> SceneGpuParams.TERRAIN_ICE_PLAIN
    SceneKind.LAVA_PLANET -> SceneGpuParams.TERRAIN_LAVA
    SceneKind.IO -> SceneGpuParams.TERRAIN_IO_SULFUR
    SceneKind.TITAN -> SceneGpuParams.TERRAIN_TITAN_LAKE
    SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS, SceneKind.NEPTUNE_BANDS,
    SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE, SceneKind.HOT_JUPITER -> SceneGpuParams.TERRAIN_CLOUD_DECK
    SceneKind.SUN_PHOTOSPHERE, SceneKind.BLACK_HOLE, SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR,
    SceneKind.MAGNETAR, SceneKind.GALAXY, SceneKind.DEEP_SEA -> SceneGpuParams.TERRAIN_NONE
    else -> SceneGpuParams.TERRAIN_GENERIC_RIDGE
}

fun terrainParamsFor(kind: SceneKind, condition: String, elevationM: Double): TerrainParams {
    val mode = terrainModeFor(kind, elevationM)
    val storm = when {
        condition.contains("尘暴") || condition.contains("强风") || condition.contains("雷") -> 0.85f
        condition.contains("云") || condition.contains("霾") -> 0.45f
        else -> 0.25f
    }
    return when (mode) {
        SceneGpuParams.TERRAIN_ALPINE ->
            TerrainParams(mode, ridgeStrength = 1.0f, horizonY = 0.60f, parallax = 0.30f, snowLine = 0.55f)
        SceneGpuParams.TERRAIN_MARS_DUNE ->
            TerrainParams(mode, ridgeStrength = 0.85f + storm * 0.15f, horizonY = 0.70f, parallax = 0.45f, snowLine = 0f)
        SceneGpuParams.TERRAIN_AIRLESS_CRATER ->
            TerrainParams(mode, ridgeStrength = 0.80f, horizonY = 0.70f, parallax = 0.40f, snowLine = 0f)
        SceneGpuParams.TERRAIN_CLOUD_DECK ->
            TerrainParams(mode, ridgeStrength = 0.70f + storm * 0.30f, horizonY = 0.58f, parallax = 0.24f, snowLine = 0f)
        SceneGpuParams.TERRAIN_GENERIC_RIDGE ->
            TerrainParams(mode, ridgeStrength = 0.70f + storm * 0.20f, horizonY = 0.66f, parallax = 0.28f, snowLine = 0.35f)
        SceneGpuParams.TERRAIN_ICE_PLAIN ->
            TerrainParams(mode, ridgeStrength = 0.55f + storm * 0.15f, horizonY = 0.72f, parallax = 0.32f, snowLine = 0.50f)
        SceneGpuParams.TERRAIN_LAVA ->
            TerrainParams(mode, ridgeStrength = 0.80f + storm * 0.20f, horizonY = 0.62f, parallax = 0.38f, snowLine = 0f)
        SceneGpuParams.TERRAIN_IO_SULFUR ->
            TerrainParams(mode, ridgeStrength = 0.65f + storm * 0.15f, horizonY = 0.68f, parallax = 0.34f, snowLine = 0f)
        SceneGpuParams.TERRAIN_TITAN_LAKE ->
            TerrainParams(mode, ridgeStrength = 0.60f + storm * 0.10f, horizonY = 0.64f, parallax = 0.30f, snowLine = 0f)
        else -> TerrainParams(SceneGpuParams.TERRAIN_NONE, ridgeStrength = 0f, horizonY = 0.70f, parallax = 0f, snowLine = 0f)
    }
}

fun fogParamsFor(kind: SceneKind, condition: String, dust: Float, elevationM: Double): FogParams {
    val mode = terrainModeFor(kind, elevationM)
    val weather = when {
        condition.contains("尘暴") || condition.contains("高尘") || condition.contains("扬尘") -> 0.70f
        condition.contains("雨") || condition.contains("雪") || condition.contains("霾") || condition.contains("雾") -> 0.55f
        condition.contains("云") -> 0.35f
        else -> 0.18f
    }
    val density = when (mode) {
        SceneGpuParams.TERRAIN_NONE -> 0f
        SceneGpuParams.TERRAIN_AIRLESS_CRATER -> weather * 0.12f
        SceneGpuParams.TERRAIN_ICE_PLAIN -> (0.12f + weather * 0.18f).coerceIn(0f, 1f)
        SceneGpuParams.TERRAIN_LAVA -> (0.35f + weather * 0.25f).coerceIn(0f, 1f)
        SceneGpuParams.TERRAIN_TITAN_LAKE -> (0.45f + weather * 0.35f).coerceIn(0f, 1f)
        SceneGpuParams.TERRAIN_ALPINE -> (0.28f + weather * 0.45f).coerceIn(0f, 1f)
        SceneGpuParams.TERRAIN_CLOUD_DECK -> (0.20f + weather * 0.35f).coerceIn(0f, 1f)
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
    terrain = terrainParamsFor(kind, condition, elevationM),
    fog = fogParamsFor(kind, condition, dust, elevationM),
    cloud = cloudParamsFor(kind, condition, dust, elevationM, quality),
    particle = particleParamsFor(kind, condition, quality),
    detailLayers = quality.tier().layerCount.coerceAtLeast(1),
)
