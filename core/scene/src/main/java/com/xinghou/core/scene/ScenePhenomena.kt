package com.xinghou.core.scene

import com.xinghou.core.model.SceneKind

/**
 * 全天体天气/现象参数（D7）：由场景类型与天气条件推导的纯函数结果，
 * 供 GLES 与程序化回退统一驱动（金星硫酸云、气态涡旋、土卫六甲烷循环、
 * 木卫一羽流、土卫二喷泉、冥王星冰原薄霾、熔岩/铁雨、雷暴闪电、霜/雨滴贴附等）。
 */
data class ScenePhenomena(
    val blueSunset: Float = 0f,
    val methaneRain: Float = 0f,
    val ironRain: Float = 0f,
    val rockRain: Float = 0f,
    val glassRain: Float = 0f,
    val lightning: Float = 0f,
    val snowHeaviness: Float = 0f,
    val rainHeaviness: Float = 0f,
    val foregroundCloud: Float = 0f,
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
    val dustGrading: Float = 0f,
    val venusSuperRotation: Float = 0f,
    val mercurySodiumTail: Float = 0f,
    val saturnRingGap: Float = 0f,
    val thinHaze: Float = 0f,
    val solarActivity: Float = 0f,
    val blackHoleBeaming: Float = 0f,
    val supernovaFilaments: Float = 0f,
    val magnetarArcs: Float = 0f,
    val galaxyArms: Float = 0f,
    val deepSeaSnow: Float = 0f,
)

/** 雪强分档（对应小米 SnowUniform 的 Small/Middle/Big 思路）：驱动层密度、尺寸与间距。 */
fun snowHeavinessFor(condition: String): Float = when {
    condition.contains("暴雪") || condition.contains("强降雪") -> 1f
    condition.contains("大雪") -> 0.85f
    condition.contains("中雪") -> 0.60f
    condition.contains("小雪") -> 0.25f
    condition.contains("雪") -> 0.55f
    else -> 0f
}

/** 雨强分档：驱动雨丝密度/速度/透明度与小/中/大雨及雷阵雨观感。 */
fun rainHeavinessFor(condition: String): Float = when {
    condition.contains("暴雨") || condition.contains("大雨") -> 1f
    condition.contains("雷阵雨") || condition.contains("雷雨") || condition.contains("雷暴") -> 0.85f
    condition.contains("中雨") || condition.contains("阵雨") -> 0.55f
    condition.contains("小雨") || condition.contains("雨") -> 0.25f
    else -> 0f
}

/** 地球云量 → 覆盖在温度文字之上的前景云丝强度（对齐小米 cloud-through-text 的轻量 2D 近似）。 */
fun foregroundCloudFor(kind: SceneKind, condition: String): Float {
    if (kind != SceneKind.EARTH_NIGHT_CLOUD) return 0f
    return when {
        condition.contains("暴") || condition.contains("雷") || condition.contains("雾") ||
            condition.contains("霾") -> 0.85f
        condition.contains("雪") || condition.contains("雨") -> 0.72f
        condition.contains("阴") -> 0.55f
        condition.contains("云") -> 0.35f
        else -> 0f
    }
}

fun scenePhenomenaFor(
    kind: SceneKind,
    condition: String,
    solarElevationDeg: Double,
): ScenePhenomena {
    val daylight = AstronomyLighting.daylightFor(solarElevationDeg)
    val rainy = condition.contains("雨") || condition.contains("雷")
    val snowy = condition.contains("雪")
    val cryoFrost = when (kind) {
        SceneKind.EARTH_NIGHT_CLOUD -> snowy || condition.contains("霜")
        SceneKind.MARS_TWILIGHT -> condition.contains("霜")
        SceneKind.PLUTO_ICE -> condition.contains("极寒") || condition.contains("霜") || condition.contains("冰")
        SceneKind.IO -> condition.contains("霜")
        SceneKind.ENCELADUS -> condition.contains("冰") || condition.contains("霜")
        else -> false
    }
    return ScenePhenomena(
        // 火星稀薄 CO₂ 大气：太阳贴近地平线时细尘前向散射呈蓝调日落
        blueSunset = if (kind == SceneKind.MARS_TWILIGHT) {
            (1f - daylight) * ((solarElevationDeg + 14.0) / 10.0).toFloat().coerceIn(0f, 1f)
        } else 0f,
        methaneRain = if (kind == SceneKind.TITAN && (condition.contains("甲烷") && (rainy || condition.contains("暴")))) 1f else 0f,
        ironRain = if ((kind == SceneKind.EXO_HOT_JUPITER || kind == SceneKind.HOT_JUPITER) && condition.contains("铁雨")) 1f else 0f,
        rockRain = if (kind == SceneKind.LAVA_PLANET && (condition.contains("岩雨") || condition.contains("岩石雨"))) 1f else 0f,
        glassRain = if ((kind == SceneKind.EXO_HOT_JUPITER || kind == SceneKind.HOT_JUPITER) && condition.contains("玻璃雨")) 1f else 0f,
        lightning = when {
            kind == SceneKind.VENUS_CLOUD ->
                if (condition.contains("放电")) 0.35f else 0f
            condition.contains("雷") || condition.contains("闪电") -> 1f
            else -> 0f
        },
        snowHeaviness = if (kind == SceneKind.EARTH_NIGHT_CLOUD && snowy) snowHeavinessFor(condition) else 0f,
        rainHeaviness = if (kind == SceneKind.EARTH_NIGHT_CLOUD && rainy) rainHeavinessFor(condition) else 0f,
        foregroundCloud = foregroundCloudFor(kind, condition),
        frost = if (cryoFrost) 1f else 0f,
        raindrop = if (kind == SceneKind.EARTH_NIGHT_CLOUD && rainy) 1f else 0f,
        sulfuric = if (kind == SceneKind.VENUS_CLOUD) 1f else 0f,
        methaneLake = if (kind == SceneKind.TITAN) 1f else 0f,
        icePlain = if (kind == SceneKind.PLUTO_ICE || kind == SceneKind.ENCELADUS) 1f else 0f,
        geyser = if (kind == SceneKind.ENCELADUS) {
            if (condition.contains("减弱")) 0.36f else 1f
        } else 0f,
        plume = if (kind == SceneKind.IO) {
            if (condition.contains("霜")) 0.18f else 1f
        } else 0f,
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
        dustGrading = if (kind == SceneKind.MARS_TWILIGHT) when {
            condition.contains("尘暴") || condition.contains("风暴") -> 1f
            condition.contains("扬尘") || condition.contains("高尘") || condition.contains("沙") -> 0.65f
            else -> 0.25f
        } else 0f,
        venusSuperRotation = if (kind == SceneKind.VENUS_CLOUD) {
            if (condition.contains("超旋")) 1.35f else 1f
        } else 0f,
        mercurySodiumTail = if (kind == SceneKind.MERCURY_SOLAR) (1f - 0.45f * daylight).coerceIn(0.35f, 1f) else 0f,
        saturnRingGap = if (kind == SceneKind.SATURN_RINGS) 1f else 0f,
        thinHaze = if (kind == SceneKind.PLUTO_ICE) 1f else 0f,
        solarActivity = if (kind == SceneKind.SUN_PHOTOSPHERE) {
            when {
                condition.contains("耀斑") || condition.contains("喷发") -> 1f
                condition.contains("活动区") || condition.contains("活跃") -> 0.86f
                condition.contains("宁静") || condition.contains("本影") -> 0.22f
                else -> 0.48f
            }
        } else 0f,
        blackHoleBeaming = if (kind == SceneKind.BLACK_HOLE) 1f else 0f,
        supernovaFilaments = if (kind == SceneKind.SUPERNOVA_REMNANT) 1f else 0f,
        magnetarArcs = if (kind == SceneKind.MAGNETAR) 1f else 0f,
        galaxyArms = if (kind == SceneKind.GALAXY) 1f else 0f,
        deepSeaSnow = if (kind == SceneKind.DEEP_SEA) 1f else 0f,
    )
}
