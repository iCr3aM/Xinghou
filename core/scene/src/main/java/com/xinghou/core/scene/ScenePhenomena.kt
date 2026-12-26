package com.xinghou.core.scene

import com.xinghou.core.model.SceneKind

/**
 * 全天体天气/现象参数（D7）：由场景类型与天气条件推导的纯函数结果，
 * 供 AGSL、GLES 与程序化回退统一驱动（金星硫酸云、土星环、气态涡旋、土卫六甲烷循环、
 * 木卫一羽流、土卫二喷泉、冥王星冰原薄霾、熔岩/铁雨、雷暴闪电、霜/雨滴贴附等）。
 */
data class ScenePhenomena(
    val blueSunset: Float = 0f,
    val methaneRain: Float = 0f,
    val ironRain: Float = 0f,
    val rockRain: Float = 0f,
    val lightning: Float = 0f,
    val frost: Float = 0f,
    val raindrop: Float = 0f,
    val sulfuric: Float = 0f,
    val methaneLake: Float = 0f,
    val icePlain: Float = 0f,
    val geyser: Float = 0f,
    val plume: Float = 0f,
    val ring: Float = 0f,
    val vortex: Float = 0f,
    val hazeLayers: Int = 0,
)

fun scenePhenomenaFor(
    kind: SceneKind,
    condition: String,
    solarElevationDeg: Double,
): ScenePhenomena {
    val daylight = AstronomyLighting.daylightFor(solarElevationDeg)
    val rainy = condition.contains("雨") || condition.contains("雷")
    val snowy = condition.contains("雪") || condition.contains("霜") || condition.contains("极寒")
    return ScenePhenomena(
        // 火星稀薄 CO₂ 大气：太阳贴近地平线时细尘前向散射呈蓝调日落
        blueSunset = if (kind == SceneKind.MARS_TWILIGHT) (1f - daylight).coerceIn(0f, 1f) else 0f,
        methaneRain = if (kind == SceneKind.TITAN && rainy) 1f else 0f,
        ironRain = if ((kind == SceneKind.EXO_HOT_JUPITER || kind == SceneKind.HOT_JUPITER) && rainy) 1f else 0f,
        rockRain = if (kind == SceneKind.LAVA_PLANET && (condition.contains("岩雨") || condition.contains("熔岩") || rainy)) 1f else 0f,
        lightning = when {
            condition.contains("雷") -> 1f
            (kind == SceneKind.EXO_HOT_JUPITER || kind == SceneKind.HOT_JUPITER) && rainy -> 0.8f
            else -> 0f
        },
        frost = if (kind == SceneKind.EARTH_NIGHT_CLOUD && snowy) 1f else 0f,
        raindrop = if (kind == SceneKind.EARTH_NIGHT_CLOUD && rainy) 1f else 0f,
        sulfuric = if (kind == SceneKind.VENUS_CLOUD) 1f else 0f,
        methaneLake = if (kind == SceneKind.TITAN) 1f else 0f,
        icePlain = if (kind == SceneKind.PLUTO_ICE || kind == SceneKind.ENCELADUS) 1f else 0f,
        geyser = if (kind == SceneKind.ENCELADUS) 1f else 0f,
        plume = if (kind == SceneKind.IO) 1f else 0f,
        ring = if (kind == SceneKind.SATURN_RINGS) 1f else 0f,
        vortex = when (kind) {
            SceneKind.JUPITER_BANDS, SceneKind.NEPTUNE_BANDS, SceneKind.EXO_HOT_JUPITER, SceneKind.HOT_JUPITER -> 1f
            else -> 0f
        },
        hazeLayers = when (kind) {
            SceneKind.TITAN -> 3
            SceneKind.VENUS_CLOUD -> 2
            SceneKind.EARTH_NIGHT_CLOUD -> 1
            else -> 0
        },
    )
}
