package com.xinghou.core.model

enum class BodyType {
    STAR,
    PLANET,
    DWARF_PLANET,
    MOON,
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
}

enum class WeatherGlyphKind {
    SUN,
    MOON,
    CLOUD,
    DUST,
    RAIN,
    SNOW,
    CLOUD_SUN,
}

enum class PillKind {
    AIR_QUALITY,
    DUST,
    RADIATION,
    VISIBILITY,
    WIND,
    SUNLIGHT,
    TEMPERATURE,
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
)

data class HourlyPoint(
    val timeLabel: String,
    val temperatureC: Int,
    val glyph: WeatherGlyphKind,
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
) {
    /** 面向界面的净名称：去掉坐标类括注，避免破坏沉浸感。 */
    val cleanNameZh: String
        get() = nameZh.replace(Regex("（约[^）]*）"), "").replace(Regex("\\(约[^)]*\\)"), "").trim()

    val displayTitle: String
        get() = if (parentNameZh.isBlank() || parentNameZh == nameZh) cleanNameZh else "$parentNameZh $cleanNameZh"
}