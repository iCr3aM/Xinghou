package com.xinghou.core.domain.alerts

import com.xinghou.core.model.AlertCertainty
import com.xinghou.core.model.AlertInput
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind
import com.xinghou.core.model.WindInfo
import com.xinghou.core.model.WindUnit

/** 特殊目录中的系外行星：与引擎 Profile 一一对应，避免新增卡漏入预警链路。 */
private val EXO_SPECIAL_IDS = setOf(
    "wasp_76b", "cancri_55_e", "kelt_9b", "k2_141b",
    "trappist_1b", "trappist_1c", "trappist_1d", "trappist_1f", "trappist_1g", "trappist_1h",
    "lhs_3844b", "kepler_10b", "wasp_121b", "kepler_16b", "toi_700_d", "ross_128b",
)

/** 预警/风险引擎的统一上下文：由 AlertInput 汇总，规则只读。 */
data class HazardContext(
    val bodyId: String,
    val parentBodyId: String,
    val model: String,
    val bodyType: String,
    val condition: String,
    val temperatureC: Int,
    val highC: Int,
    val lowC: Int,
    val highK: Double?,
    val lowK: Double?,
    val diurnalRangeK: Double?,
    val dustLevel: Float?,
    val dustTau: Double?,
    val wind: WindInfo?,
    val visibilityKm: Double?,
    val precipProbabilityPct: Int?,
    val precipMm: Double?,
    val pressureHpa: Double?,
    val uvIndex: Double?,
    val radiationLevel: String?,
    val probabilityPct: Int?,
    val solarElevationDeg: Double?,
    val localHour: Int,
    val periodPhase: Float?,
    val forecastKind: String,
    val elevationM: Double,
    val yesterdayLowC: Int?,
    val forecastHighsC: List<Int>,
    val forecastLowsC: List<Int>,
    val extremeTemperatureK: Double?,
) {
    val isEarth: Boolean get() = model == "EARTH" || parentBodyId == "earth" || bodyId.startsWith("earth_")
    val isMars: Boolean get() = model == "MARS" || parentBodyId == "mars" || bodyId.startsWith("mars_")
    val isVenus: Boolean get() = model == "VENUS" || parentBodyId == "venus" || bodyId.startsWith("venus_")
    val isMoon: Boolean get() = model == "MOON" || parentBodyId == "moon" || bodyId.startsWith("moon_")
    val isMercury: Boolean get() = model == "MERCURY" || parentBodyId == "mercury" || bodyId.startsWith("mercury_")
    val isSun: Boolean get() = model == "SUN" || parentBodyId == "sun" || bodyId.startsWith("sun_")
    val isGiant: Boolean get() = model == "GIANT" || parentBodyId in setOf("jupiter", "saturn", "uranus", "neptune")
    val isTitan: Boolean get() = bodyId == "titan" || parentBodyId == "titan"
    val isExoplanet: Boolean get() = model == "EXOPLANET" || model == "EQUILIBRIUM" ||
        bodyId.startsWith("exo_") || parentBodyId == "exo_rocky" || parentBodyId == "exo_hot_jupiter" ||
        parentBodyId == "exo_sub_neptune" || bodyId in EXO_SPECIAL_IDS
    val windSpeedMps: Double? get() = wind?.takeIf { it.unit == WindUnit.MPS }?.speed
    val thermalRangeC: Int get() = (highC - lowC).coerceAtLeast(0)

    companion object {
        fun from(input: AlertInput): HazardContext = HazardContext(
            bodyId = input.bodyId,
            parentBodyId = input.parentBodyId,
            model = input.model,
            bodyType = input.bodyType,
            condition = input.condition,
            temperatureC = input.temperatureC,
            highC = input.highC,
            lowC = input.lowC,
            highK = input.highK,
            lowK = input.lowK,
            diurnalRangeK = input.diurnalRangeK,
            dustLevel = input.dustLevel,
            dustTau = input.dustTau,
            wind = input.wind,
            visibilityKm = input.visibilityKm,
            precipProbabilityPct = input.precipProbabilityPct,
            precipMm = input.precipMm,
            pressureHpa = input.pressureHpa,
            uvIndex = input.uvIndex,
            radiationLevel = input.radiationLevel,
            probabilityPct = input.probabilityPct,
            solarElevationDeg = input.solarElevationDeg,
            localHour = input.localHour,
            periodPhase = input.periodPhase,
            forecastKind = input.forecastKind,
            elevationM = input.elevationM,
            yesterdayLowC = input.yesterdayLowC,
            forecastHighsC = input.forecastHighsC,
            forecastLowsC = input.forecastLowsC,
            extremeTemperatureK = input.extremeTemperatureK,
        )
    }
}

/** 单条规则输出，由 AlertEngine 映射为 WeatherAlert 并补稳定时间戳 / 有效期 / 排序。 */
data class HazardResult(
    val rule: String,
    val kind: HazardKind,
    val category: HazardCategory,
    val severity: AlertSeverity,
    val certainty: AlertCertainty,
    val title: String,
    val body: String,
    val action: String? = null,
    val onsetHours: Int? = null,
    val durationHours: Int? = null,
    val probabilityPct: Int? = null,
    val persistent: Boolean = false,
    /** 温度等阈值持续满足的长期风险：无结束时间与生效时长。 */
    val longTerm: Boolean = false,
    /** 已生效的持续型风险：显示“已生效”，而不是“预计 x 小时后影响”。 */
    val ongoing: Boolean = false,
)

interface HazardRule {
    val id: String
    fun evaluate(ctx: HazardContext): List<HazardResult>
}

/** 预报区间内全部高于等于阈值时才判定为长期风险；预报缺失时退回限时提示。 */
internal fun HazardContext.persistsAbove(values: List<Int>, threshold: Int): Boolean =
    values.isNotEmpty() && values.all { it >= threshold }

/** 预报区间内全部低于等于阈值时才判定为长期风险；预报缺失时退回限时提示。 */
internal fun HazardContext.persistsBelow(values: List<Int>, threshold: Int): Boolean =
    values.isNotEmpty() && values.all { it <= threshold }

internal fun AlertSeverity.raised(levels: Int = 1): AlertSeverity =
    AlertSeverity.values()[(ordinal + levels).coerceIn(0, AlertSeverity.values().lastIndex)]

internal fun formatVisibility(km: Double): String = when {
    km >= 10 -> "${(km / 10).toInt() * 10} km"
    km >= 1 -> String.format(java.util.Locale.US, "%.1f km", km)
    else -> "${(km * 1000).toInt()} m"
}
