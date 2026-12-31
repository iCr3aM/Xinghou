package com.xinghou.core.model

enum class BodyType {
    STAR,
    PLANET,
    DWARF_PLANET,
    MOON,
    ASTEROID,
    COMET,
    PROBE,
    BLACK_HOLE,
    SUPERNOVA_REMNANT,
    SUPERNOVA_PROGENITOR,
    NOVA,
    MAGNETAR,
    GALAXY,
}

enum class TemperatureKind {
    /** 有固体表面的地表温度。 */
    SURFACE,

    /** 气态巨行星统一采用的 1 bar 气压层温度。 */
    REFERENCE_1BAR,

    /** 太阳光球有效温度。 */
    PHOTOSPHERE,

    /** 太阳黑子本影温度。 */
    SUNSPOT_UMBRA,

    /** 太阳日冕温度。 */
    CORONA,

    /** 太阳核心温度。 */
    SOLAR_CORE,

    /** 系外行星平衡温度。 */
    EQUILIBRIUM,

    /** 深海最深处温度。 */
    DEEP_SEA,

    /** 吸积流电子温度（黑洞）。 */
    ACCRETION_PLASMA,

    /** 激波等离子体温度（超新星遗迹/新星）。 */
    SHOCK_PLASMA,

    /** 磁星表面温度。 */
    MAGNETAR_SURFACE,

    /** 再发新星白矮星表面/包层温度。 */
    NOVA_SURFACE,

    /** 星际介质等离子体温度（旅行者号）。 */
    INTERSTELLAR_PLASMA,

    /** 静默探测器 RTG 核心余温（Pu-238 衰变缓降）。 */
    RTG_CORE,

    /** 深空观测平台结构温度（遮阳板热/冷侧）。 */
    PROBE_PLATFORM,
}

enum class SceneKind {
    EARTH_NIGHT_CLOUD,
    MARS_TWILIGHT,
    MOON_NIGHT,
    MERCURY_SOLAR,
    VENUS_CLOUD,
    JUPITER_BANDS,
    SATURN_RINGS,
    PLUTO_ICE,
    SUN_PHOTOSPHERE,
    EXO_ROCKY,
    EXO_HOT_JUPITER,
    EXO_SUB_NEPTUNE,
    URANUS_BANDS,
    NEPTUNE_BANDS,
    DEEP_SEA,
    BLACK_HOLE,
    SUPERNOVA_REMNANT,
    SUPERNOVA_PROGENITOR,
    MAGNETAR,
    TITAN,
    IO,
    ENCELADUS,
    HOT_JUPITER,
    LAVA_PLANET,
    GALAXY,
}

enum class WeatherGlyphKind {
    SUN,
    MOON,
    CLOUD,
    DUST,
    RAIN,
    SNOW,
    CLOUD_SUN,
    FLARE,
    SHOCK,
    MAGNETAR,
    IRON_RAIN,
    METHANE,
    PLUME,
    GEYSER,
    LAVA,
}

enum class PillKind {
    AIR_QUALITY,
    DUST,
    RADIATION,
    VISIBILITY,
    WIND,
    SUNLIGHT,
    TEMPERATURE,
    WATER_PRESSURE,
}

/**
 * 主题 token 使用 ARGB Long，方便纯 Kotlin 模块保存；
 * UI 层通过 Color(argb) 转为 Compose Color。
 */
data class SceneSpec(
    val kind: SceneKind,
    val topColor: Long,
    val midColor: Long,
    val bottomColor: Long,
    val contentTopColor: Long,
    val contentBottomColor: Long,
    val accentStartColor: Long,
    val accentMidColor: Long,
    val accentEndColor: Long,
)

data class ForecastDay(
    val label: String,
    val dateText: String = "",
    val condition: String,
    val glyph: WeatherGlyphKind,
    val lowC: Int,
    val highC: Int,
    val nightCondition: String = condition,
    val nightGlyph: WeatherGlyphKind = glyph,
    val aqiText: String? = null,
    val windText: String? = null,
    val lowK: Double? = null,
    val highK: Double? = null,
    val probability: Int? = null,
    val wind: WindInfo? = null,
    val probabilityCalibrated: Boolean = false,
)

data class HourlyPoint(
    val timeLabel: String,
    val temperatureC: Int,
    val glyph: WeatherGlyphKind,
    val temperatureK: Double? = null,
    val probability: Int? = null,
    val wind: WindInfo? = null,
    val precipitationProbabilityPct: Int? = null,
    val precipitationMm: Double? = null,
    val cloudCoverPct: Int? = null,
    val probabilityCalibrated: Boolean = false,
)

data class DetailMetric(
    val title: String,
    val value: String,
    val caption: String,
    val meterFraction: Float? = null,
)

enum class AdviceIcon {
    SUIT,
    SHIELD,
    SUN,
    THERMO,
    WIND,
    DUST,
    PRESSURE,
    WATER,
    PULSE,
    SLEEP,
    SIGNAL,
    OBSERVE,
    EQUIPMENT,
    STORM,
}

data class LifeAdvice(
    val label: String,
    val glyphKey: String = "dot",
    val icon: AdviceIcon = AdviceIcon.OBSERVE,
    val reason: String = "",
    val detail: String = "",
)

data class EnvironmentPill(
    val text: String,
    val kind: PillKind,
)

data class CelestialBody(
    val id: String,
    val parentBodyId: String = id,
    val parentNameZh: String = "",
    val nameZh: String,
    val nameEn: String,
    val bodyType: BodyType,
    val landable: Boolean,
    val primaryMetricLabel: String,
    val temperatureKind: TemperatureKind,
    val locationName: String,
    val condition: String,
    val temperatureC: Int,
    val highC: Int,
    val lowC: Int,
    val environmentPill: EnvironmentPill,
    val scene: SceneSpec,
    val forecast: List<ForecastDay>,
    val forecast15: List<ForecastDay> = emptyList(),
    val hourly: List<HourlyPoint>,
    val details: List<DetailMetric>,
    val advice: List<LifeAdvice>,
    val climateSpec: ClimateSpec? = null,
    val parentNameEn: String = "",
    val category: String = "",
    val aliases: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val shortNameZh: String = "",
    val subtitleZh: String = "",
    val extremeTemperatureK: Double? = null,
    val extremeHighK: Double? = null,
    val extremeLowK: Double? = null,
    val forecastKind: String = "NORMAL",
    val specialSpec: SpecialSpec? = null,
    val solarElevationDeg: Double = 35.0,
    val solarAzimuthDeg: Double = 180.0,
    val metrics: AtmosphericMetrics = AtmosphericMetrics(),
    val wind: WindInfo? = null,
    val yesterday: DayActual? = null,
    val alerts: List<WeatherAlert> = emptyList(),
    val surfaceGravityMps2: Double? = null,
    val solarDayHours: Double? = null,
    val siderealRotationHours: Double? = null,
    val distanceLy: Double? = null,
    val commDelayOneWaySecondsMin: Double? = null,
    val commDelayOneWaySecondsMax: Double? = null,
) {
    /** 面向界面的净名称：去掉坐标类括注，避免破坏沉浸感。 */
    val cleanNameZh: String
        get() = nameZh.replace(Regex("（约[^）]*）"), "").replace(Regex("\\(约[^)]*\\)"), "").trim()

    val displayTitle: String
        get() = when {
            shortNameZh.isNotBlank() -> when {
                // 地球表面地点的短名（如“马瑙斯”“雅库茨克”）仍需保留“地球”前缀
                parentNameZh == "地球" && !shortNameZh.startsWith(parentNameZh) -> "$parentNameZh $shortNameZh"
                else -> shortNameZh
            }
            parentNameZh.isBlank() || cleanNameZh.startsWith(parentNameZh) -> cleanNameZh
            parentNameZh == nameZh -> cleanNameZh
            else -> "$parentNameZh $cleanNameZh"
        }
}

/** 特殊天体活动概率配置：只有已校准且有明确来源的 Poisson 速率才给出百分比。 */
data class EventRateSpec(
    val mode: String,
    val ratePerDayMin: Double? = null,
    val ratePerDayMax: Double? = null,
    val referenceUrl: String,
    val calibrated: Boolean = false,
)

/** 特殊天体运行期天气配置：温度用 K 表示，避免普通 Int 摄氏度溢出。 */
data class SpecialSpec(
    val pattern: String,
    val baseTempK: Double,
    val swingK: Double = 0.0,
    val periodHours: Double = 24.0,
    val phaseOffset: Double = 0.0,
    val extremeHighK: Double = baseTempK,
    val extremeLowK: Double = baseTempK,
    val forecastKind: String = "DETERMINISTIC",
    val windText: String = "",
    val pillText: String = "",
    val pillKind: PillKind = PillKind.RADIATION,
    val alertWord: String = "",
    val periodKind: String = "NONE",
    val orbitPeriodHours: Double? = null,
    val precessionPeriodHours: Double? = null,
    val eventRate: EventRateSpec? = null,
)