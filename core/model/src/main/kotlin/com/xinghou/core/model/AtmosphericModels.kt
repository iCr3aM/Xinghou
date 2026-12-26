package com.xinghou.core.model

import kotlin.math.roundToInt

enum class WindUnit { MPS, KM_S, C, TEXT }

/** 结构化风场：大气天体带方向，等离子体 / 光速流仅有幅值与单位。 */
data class WindInfo(
    val speed: Double,
    val unit: WindUnit = WindUnit.MPS,
    val directionDeg: Int? = null,
    val label: String? = null,
) {
    val hasDirection: Boolean get() = directionDeg != null && unit != WindUnit.TEXT

    fun speedText(): String = when (unit) {
        WindUnit.MPS -> String.format(java.util.Locale.US, "%.1f m/s", speed)
        WindUnit.KM_S -> String.format(java.util.Locale.US, "%,.0f km/s", speed)
        WindUnit.C -> String.format(java.util.Locale.US, "%.2fc", speed)
        WindUnit.TEXT -> label.orEmpty()
    }

    fun displayText(): String {
        if (!label.isNullOrBlank()) return label
        val dir = directionDeg?.let { directionLabel(it) }
        return if (dir != null) "$dir ${speedText()}" else speedText()
    }

    fun shortText(): String = when (unit) {
        WindUnit.TEXT -> label.orEmpty()
        WindUnit.C -> String.format(java.util.Locale.US, "%.2fc", speed)
        WindUnit.KM_S -> String.format(java.util.Locale.US, "%,.0f km/s", speed)
        WindUnit.MPS -> String.format(java.util.Locale.US, "%.1f m/s", speed)
    }

    companion object {
        fun directionLabel(deg: Int): String {
            val normalized = ((deg % 360) + 360) % 360
            val labels = arrayOf("北", "东北", "东", "东南", "南", "西南", "西", "西北")
            val index = ((normalized + 22.5) / 45.0).toInt() % 8
            return "${labels[index]}风"
        }

        fun parse(text: String?): WindInfo? {
            val raw = text?.trim().orEmpty()
            if (raw.isEmpty()) return null
            val number = Regex("[-+]?\\d[\\d,]*(?:\\.\\d+)?").find(raw)?.value
                ?.replace(",", "")?.toDoubleOrNull()
            val unit = when {
                raw.contains("km/s") -> WindUnit.KM_S
                raw.contains("m/s") -> WindUnit.MPS
                raw.contains("0.99c") || raw.endsWith("c") || raw.contains(" c") -> WindUnit.C
                else -> WindUnit.TEXT
            }
            if (number == null || unit == WindUnit.TEXT) {
                return WindInfo(speed = 0.0, unit = WindUnit.TEXT, directionDeg = null, label = raw)
            }
            val deg = when {
                raw.startsWith("东南") -> 135
                raw.startsWith("东北") -> 45
                raw.startsWith("西南") -> 225
                raw.startsWith("西北") -> 315
                raw.startsWith("东") -> 90
                raw.startsWith("南") -> 180
                raw.startsWith("西") -> 270
                raw.startsWith("北") -> 0
                else -> null
            }
            val label = if (unit == WindUnit.KM_S || unit == WindUnit.C) raw else null
            return WindInfo(speed = number, unit = unit, directionDeg = deg, label = label)
        }
    }
}

/** 结构化大气指标：只填可推导字段，缺失保持 null，界面按可用性降级。 */
data class AtmosphericMetrics(
    val pressureHpa: Double? = null,
    val pressureText: String? = null,
    val humidityPct: Double? = null,
    val visibilityKm: Double? = null,
    val uvIndex: Double? = null,
    val radiationLevel: String? = null,
    val dustTau: Double? = null,
    val precipProbabilityPct: Int? = null,
    val precipMm: Double? = null,
    val cloudCoverPct: Int? = null,
) {
    val hasPressure: Boolean get() = pressureHpa != null || !pressureText.isNullOrBlank()
}

/** 前一日实际值：由同一确定性引擎按前一日时刻计算，独立于 15 日列表。 */
data class DayActual(
    val dateText: String,
    val condition: String,
    val glyph: WeatherGlyphKind,
    val nightCondition: String = condition,
    val nightGlyph: WeatherGlyphKind = glyph,
    val lowC: Int,
    val highC: Int,
    val lowK: Double? = null,
    val highK: Double? = null,
    val wind: WindInfo? = null,
)

enum class AlertSeverity { INFO, NOTICE, WARN, SEVERE }

enum class HazardKind { WARNING, RISK, WATCH }

enum class HazardCategory { THERMAL, ATMOSPHERE, WIND, RADIATION, ACTIVITY, ORBITAL, ENVIRONMENT }

enum class AlertCertainty { OBSERVED, LIKELY, POSSIBLE, WATCHING }

/** 预警输入：由引擎按当前时刻汇总，字段为 null 时对应规则不触发。 */
data class AlertInput(
    val bodyId: String,
    val parentBodyId: String,
    val condition: String,
    val temperatureC: Int,
    val highC: Int,
    val lowC: Int,
    val dustLevel: Float? = null,
    val dustTau: Double? = null,
    val wind: WindInfo? = null,
    val visibilityKm: Double? = null,
    val precipProbabilityPct: Int? = null,
    val probabilityPct: Int? = null,
    val solarElevationDeg: Double? = null,
    val localHour: Int = 12,
    val periodPhase: Float? = null,
    val forecastKind: String = "NORMAL",
    val model: String = "",
    val elevationM: Double = 0.0,
    val highK: Double? = null,
    val lowK: Double? = null,
    val diurnalRangeK: Double? = null,
    val precipMm: Double? = null,
    val pressureHpa: Double? = null,
    val uvIndex: Double? = null,
    val radiationLevel: String? = null,
    val yesterdayLowC: Int? = null,
    val forecastHighsC: List<Int> = emptyList(),
    val forecastLowsC: List<Int> = emptyList(),
    val extremeTemperatureK: Double? = null,
    val bodyType: String = "",
)

data class WeatherAlert(
    val id: String,
    val dedupeKey: String,
    val title: String,
    val severity: AlertSeverity,
    val updatedAtMillis: Long,
    val validFromMillis: Long? = null,
    val expiresAtMillis: Long? = null,
    val onsetText: String? = null,
    val probabilityPct: Int? = null,
    val body: String,
    val action: String? = null,
    val kind: HazardKind = HazardKind.WARNING,
    val category: HazardCategory = HazardCategory.ENVIRONMENT,
    val certainty: AlertCertainty? = null,
    val persistent: Boolean = false,
    /** 温度等阈值持续满足的长期风险：无结束时间，不计入环境提示。 */
    val longTerm: Boolean = false,
    val probabilityCalibrated: Boolean = false,
)

object WindMath {
    fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
}
