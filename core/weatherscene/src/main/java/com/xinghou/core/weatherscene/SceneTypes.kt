package com.xinghou.core.weatherscene

import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.ScenePhenomena

/**
 * 新气候展示引擎的纯数据模型：配置驱动的天气预设、时段关键帧、云布局、降水与帧计划。
 * 不包含任何 Android/GL 依赖，供 JVM 黄金测试与 GLES 渲染层共同消费。
 */
object SceneMode {
    const val ATMOSPHERE = 0
    const val AIRLESS = 1
    const val DECK = 2
    const val SUN = 3
    const val BLACK_HOLE = 4
    const val SUPERNOVA = 5
    const val MAGNETAR = 6
    const val GALAXY = 7
    const val DEEP_SEA = 8
}

/** 场景主路径渲染档位；启动时定档，运行期不再切换。 */
enum class QualityTier(
    val label: String,
    val internalScale: Float,
    val maxCloudLayers: Int,
    val snowLayers: Int,
    val rainLayers: Int,
    val fogSteps: Int,
    val allowLightning: Boolean,
    val animated: Boolean,
) {
    HIGH("high", 1.0f, 12, 5, 4, 6, true, true),
    MEDIUM("medium", 0.75f, 8, 4, 3, 4, true, true),
    LOW("low", 0.5f, 4, 3, 2, 0, true, true),
    LITE("lite", 0.6f, 3, 2, 2, 0, false, true),
    STATIC("static", 0f, 0, 0, 0, 0, false, false),
    ;

    val liveSwipe: Boolean get() = this == HIGH || this == MEDIUM
    val usesGl: Boolean get() = this != STATIC
}

/** 天气预设：每种预设拥有独立关键帧、云布局数量、降水/氛围参数与静态回退图名。 */
enum class WeatherPreset(
    val overlayName: String,
    val minClouds: Int,
    val maxClouds: Int,
    val cloudAlpha: Float,
    val fogWeight: Float,
    val dustWeight: Float,
) {
    CLEAR_DAY("clear", 0, 1, 0.50f, 0f, 0f),
    CLEAR_NIGHT("clear", 0, 0, 0f, 0f, 0f),
    PARTLY("partly", 3, 4, 0.70f, 0f, 0f),
    CLOUDY("cloudy", 5, 6, 0.82f, 0.10f, 0f),
    OVERCAST("overcast", 8, 10, 0.94f, 0.20f, 0f),
    FOG("fog", 4, 6, 0.55f, 0.85f, 0f),
    HAZE("haze", 3, 5, 0.45f, 0.75f, 0.30f),
    DUST("dust", 4, 6, 0.50f, 0.35f, 0.95f),
    RAIN_LIGHT("rain", 5, 7, 0.86f, 0.35f, 0f),
    RAIN_MID("rain", 7, 9, 0.92f, 0.45f, 0f),
    RAIN_HEAVY("rain", 9, 11, 0.97f, 0.55f, 0f),
    THUNDER("thunder", 10, 12, 1.00f, 0.60f, 0f),
    SNOW_LIGHT("snow", 5, 6, 0.82f, 0.35f, 0f),
    SNOW_MID("snow", 6, 8, 0.88f, 0.45f, 0f),
    SNOW_HEAVY("snow", 8, 10, 0.94f, 0.55f, 0f),
    BLIZZARD("snow", 10, 12, 1.00f, 0.65f, 0f),
    EXOTIC("partly", 2, 5, 0.60f, 0.15f, 0.10f),
}

/** 天空可见度：决定天空、太阳/月亮/星空与气态云顶分支。 */
enum class SkyVisibility(val code: Float) {
    OPEN_SKY(0f),
    AIRLESS(1f),
    HAZE_SKY(2f),
    GAS_OPAQUE(3f),
    EMISSIVE(4f),
}

/**
 * 云型主图层：bank 0=阴天云幕、1=积雨云塔、2=薄云；
 * 坐标与漂移保持居中不循环平铺，仅做轻微呼吸漂移避免接缝。
 */
data class CloudBankLayer(
    val bank: Int,
    val scaleW: Float,
    val yTop: Float,
    val alpha: Float,
    val phase: Float,
    val breatheSpeed: Float,
)

/** 通用云型：地球/火星/土卫六使用体积云切片，金星与其余天体使用专属程序化云系。 */
object CloudMorph {
    const val NONE = 0
    const val PHOTO_BANKS = 1
    const val ASH_PLUME = 2
    const val SO2_PLUME = 3
    const val EXO_HAZE = 4
    const val VENUS_DECK = 5
}

enum class IlluminatorKind { NONE, SUN, STAR, MOON }

/** 光照天体：所有场景唯一发光体，位置按天气/场景锚定，大小按真实距离换算并受可读上限压缩。 */
data class IlluminatorSpec(
    val kind: IlluminatorKind = IlluminatorKind.NONE,
    val visible: Boolean = false,
    val angularDeg: Float = 0.533f,
    val realAngularDeg: Float = 0.533f,
    val colorArgb: Int = 0xFFFFF5E4.toInt(),
    val intensity: Float = 1f,
    val halo: Float = 1f,
    val x: Float = 0.72f,
    val y: Float = 0.20f,
)

/** 场景到内容区的统一渐隐策略：Compose / GL / 静态回退共用同一组停靠点。 */
object TransitionMask {
    const val EXTRA_FADE_FRACTION = 0.30f
    const val FADE_WIDTH_RATIO = 0.67f

    /** 顶部云幕和近景粒子的垂直软边。裁切前已经归零，避免 Hero 末行直接截断。 */
    fun foregroundAlpha(y: Float): Float {
        val t = ((0.98f - y) / 0.38f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun fadeRange(heroFraction: Float, scrollFraction: Float): Pair<Float, Float> {
        val hero = heroFraction.coerceIn(0f, 1f)
        val scroll = scrollFraction.coerceIn(0f, 1f)
        // scroll 是已滚过的 Hero 比例，不是屏幕比例。按剩余高度收缩，横滑回来也沿用同一视口。
        val end = (hero * (1f + EXTRA_FADE_FRACTION)).coerceAtMost(1f) * (1f - scroll)
        val width = (end * FADE_WIDTH_RATIO).coerceAtLeast(0.08f)
        val start = (end - width).coerceAtLeast(0f)
        return start to end
    }
}

/** 降水类型与强度；强度只影响密度/速度/透明度，不改变档位层数。 */
enum class PrecipKind { NONE, RAIN, SNOW, METHANE_RAIN, IRON_RAIN, ROCK_RAIN, GLASS_RAIN }

data class PrecipPlan(
    val kind: PrecipKind,
    val intensity: Float,
    val layers: Int,
    val windSlope: Float,
    val colorArgb: Int,
) {
    companion object {
        val None = PrecipPlan(PrecipKind.NONE, 0f, 0, 0f, 0xFFFFFFFF.toInt())
    }
}

/** 时段关键帧：云色、叠加色、雾/曝光/太阳强度；夜间/晨昏/白天连续插值。 */
data class TimeKeyframe(
    val tintArgb: Int,
    val tintAlpha: Float,
    val cloudLightArgb: Int,
    val cloudDarkArgb: Int,
    val cloudAlphaMul: Float,
    val hazeAlpha: Float,
    val sunAlpha: Float,
    val starAlpha: Float,
    val exposure: Float,
)

data class WeatherKeyframes(
    val night: TimeKeyframe,
    val dawn: TimeKeyframe,
    val day: TimeKeyframe,
    val dusk: TimeKeyframe,
) {
    /** 由现有天文输入（daylight/twilight）采样：夜↔昼插值，再按晨昏权重混入暖色关键帧。 */
    fun sample(daylight: Float, twilight: Float): TimeKeyframe {
        val d = daylight.coerceIn(0f, 1f)
        val base = lerpTime(night, day, d)
        val t = twilight.coerceIn(0f, 1f)
        if (t <= 0f) return base
        val warm = lerpTime(dawn, dusk, 0.5f)
        return lerpTime(base, warm, t * 0.55f)
    }
}

internal fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

internal fun lerpChannel(a: Int, b: Int, t: Float, shift: Int): Int {
    val ca = (a shr shift) and 0xFF
    val cb = (b shr shift) and 0xFF
    return (ca + (cb - ca) * t + 0.5f).toInt().coerceIn(0, 255)
}

internal fun lerpArgb(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    return (0xFF shl 24) or
        (lerpChannel(a, b, k, 16) shl 16) or
        (lerpChannel(a, b, k, 8) shl 8) or
        lerpChannel(a, b, k, 0)
}

internal fun lerpTime(a: TimeKeyframe, b: TimeKeyframe, t: Float): TimeKeyframe {
    val k = t.coerceIn(0f, 1f)
    if (k <= 0f) return a
    if (k >= 1f) return b
    return TimeKeyframe(
        tintArgb = lerpArgb(a.tintArgb, b.tintArgb, k),
        tintAlpha = lerp(a.tintAlpha, b.tintAlpha, k),
        cloudLightArgb = lerpArgb(a.cloudLightArgb, b.cloudLightArgb, k),
        cloudDarkArgb = lerpArgb(a.cloudDarkArgb, b.cloudDarkArgb, k),
        cloudAlphaMul = lerp(a.cloudAlphaMul, b.cloudAlphaMul, k),
        hazeAlpha = lerp(a.hazeAlpha, b.hazeAlpha, k),
        sunAlpha = lerp(a.sunAlpha, b.sunAlpha, k),
        starAlpha = lerp(a.starAlpha, b.starAlpha, k),
        exposure = lerp(a.exposure, b.exposure, k),
    )
}

/** 天体输入参数：由现有气候/天文/现象纯数据转换而来，不重写气候物理。 */
data class WeatherSceneSpec(
    val bodyId: String,
    val kind: SceneKind,
    val mode: Int,
    val deckStyle: Int,
    val preset: WeatherPreset,
    val topArgb: Int,
    val midArgb: Int,
    val bottomArgb: Int,
    val contentTopArgb: Int = topArgb,
    val contentMidArgb: Int = midArgb,
    val contentBottomArgb: Int = bottomArgb,
    val sunArgb: Int,
    val hazeArgb: Int,
    val cloudLightArgb: Int,
    val cloudDarkArgb: Int,
    val cloudColorArgb: Int,
    val sunX: Float,
    val sunY: Float,
    val moonX: Float,
    val moonY: Float,
    val daylight: Float,
    val twilight: Float,
    val night: Float,
    val starIntensity: Float,
    val scintillation: Float = 0f,
    val hazeDensity: Float,
    val dust: Float,
    val exposure: Float,
    val spin: Float,
    val moonPhase: Float,
    val earthshine: Float,
    val phenomena: ScenePhenomena,
    val keyframes: WeatherKeyframes,
    /** 面南观察时向屏幕右侧为正；未知时沿用预设风。 */
    val crosswindMps: Float? = null,
    val skyVisibility: SkyVisibility = SkyVisibility.OPEN_SKY,
    val showMoon: Boolean = false,
    val sunVisible: Boolean = true,
    val sunAngularDeg: Float = 0.533f,
    val illuminator: IlluminatorSpec = IlluminatorSpec(),
)

/** 渲染帧计划：配置驱动后的确定性输出，GLES 引擎只读取该结构与资源清单。 */
data class FramePlan(
    val bodyId: String,
    val preset: WeatherPreset,
    val tier: QualityTier,
    val mode: Int,
    val deckStyle: Int,
    val topArgb: Int,
    val midArgb: Int,
    val bottomArgb: Int,
    val contentTopArgb: Int,
    val contentMidArgb: Int,
    val contentBottomArgb: Int,
    val sunArgb: Int,
    val hazeArgb: Int,
    val cloudLightArgb: Int,
    val cloudDarkArgb: Int,
    val cloudColorArgb: Int,
    val sunX: Float,
    val sunY: Float,
    val sunAngularDeg: Float,
    val moonX: Float,
    val moonY: Float,
    val daylight: Float,
    val twilight: Float,
    val night: Float,
    val starIntensity: Float,
    val scintillation: Float = 0f,
    val hazeDensity: Float,
    val dust: Float,
    val exposure: Float,
    val spin: Float,
    val moonPhase: Float,
    val earthshine: Float,
    val phenomena: ScenePhenomena,
    val cloudBankLayers: List<CloudBankLayer>,
    val cloudCover: Float,
    val skyVisibility: SkyVisibility,
    val showMoon: Boolean,
    val sunVisible: Boolean,
    val precip: PrecipPlan,
    val fogSteps: Int,
    val lightningEnabled: Boolean,
    val animated: Boolean,
    val overlayName: String,
    val illuminator: IlluminatorSpec = IlluminatorSpec(),
    val cloudMorph: Int = CloudMorph.PHOTO_BANKS,
)
