package com.xinghou.core.domain.climate

import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.TemperatureUnit
import java.util.Locale
import kotlin.math.roundToInt

enum class InstrumentVisual { HORIZON, ARC, SCALE, PRESSURE, COMPASS }

data class InstrumentCardSnapshot(
    val title: String,
    val value: String,
    val caption: String,
    val visual: InstrumentVisual,
    val fraction: Float,
    val directionDeg: Int? = null,
    val segments: Int = 5,
)

private val kScalePattern = Regex("\\d\\s*K\\b")

private fun isCleanTempLabel(text: String): Boolean =
    text.isNotBlank() && !kScalePattern.containsMatchIn(text) && !text.contains("10^9") && !text.contains("10^")

private fun temperatureKindLabel(kind: TemperatureKind): String = when (kind) {
    TemperatureKind.SURFACE -> "地表温度"
    TemperatureKind.REFERENCE_1BAR -> "气压层温度"
    TemperatureKind.PHOTOSPHERE -> "光球温度"
    TemperatureKind.SUNSPOT_UMBRA -> "黑子本影温度"
    TemperatureKind.CORONA -> "日冕温度"
    TemperatureKind.SOLAR_CORE -> "太阳核心温度"
    TemperatureKind.EQUILIBRIUM -> "平衡温度"
    TemperatureKind.DEEP_SEA -> "深海温度"
    TemperatureKind.ACCRETION_PLASMA -> "吸积流温度"
    TemperatureKind.SHOCK_PLASMA -> "激波温度"
    TemperatureKind.MAGNETAR_SURFACE -> "磁星表面温度"
    TemperatureKind.NOVA_SURFACE -> "包层温度"
    TemperatureKind.INTERSTELLAR_PLASMA -> "星际等离子体温度"
    TemperatureKind.RTG_CORE -> "RTG 余温"
    TemperatureKind.PROBE_PLATFORM -> "平台温度"
}

/** 观测仪表四格纯映射：数值与游标均来自真实字段，未校准概率不进入游标。 */
fun instrumentCardsFor(body: CelestialBody, unit: TemperatureUnit): List<InstrumentCardSnapshot> {
    val metrics = body.metrics
    val details = body.details
    val special = body.forecastKind != "NORMAL"
    if (special) {
        // 周期/节律事实行标题匹配集：轨道/自转/公转/脉冲/潮汐/昼夜 均为节律口径，
        // 避免回落 details[2] 时把"状态/大气"类行错位到"周期与节律"卡。
        val period = details.firstOrNull {
            val t = it.title
            t.contains("周期") || t.contains("节律") || t.contains("轨道") ||
                t.contains("自转") || t.contains("公转") || t.contains("脉冲") ||
                t.contains("潮汐") || t.contains("昼夜")
        }?.value ?: details.getOrNull(2)?.value ?: "—"
        val prob = instrumentProbability(body.alerts, body.forecast)
        val probCaption = prob?.let { "24 小时活动概率 $it%" }
            ?: if (body.forecastKind == "PROBABILITY") "监测中" else "周期节律平稳"
        val probFraction = if (prob != null) (prob / 100f).coerceIn(0f, 1f) else 0.5f
        val rawTempLabel = details.firstOrNull { it.title.contains("温度基准") }?.value
        val tempCaption = when {
            rawTempLabel != null && isCleanTempLabel(rawTempLabel) -> rawTempLabel
            else -> temperatureKindLabel(body.temperatureKind)
        }
        val wind = body.wind
        return listOf(
            InstrumentCardSnapshot("周期与节律", period, "随周期节律变化", InstrumentVisual.HORIZON, 0.5f),
            InstrumentCardSnapshot("活动与概率", body.condition, probCaption, InstrumentVisual.SCALE, probFraction),
            InstrumentCardSnapshot(
                "观测与温度",
                TemperatureFormatter.formatBody(body, unit, compact = true),
                tempCaption,
                InstrumentVisual.ARC,
                0.55f,
            ),
            InstrumentCardSnapshot(
                "流动与风场",
                wind?.shortText() ?: details.getOrNull(3)?.value ?: "—",
                "查看层流动",
                if (wind?.hasDirection == true) InstrumentVisual.COMPASS else InstrumentVisual.SCALE,
                0.6f,
                directionDeg = wind?.directionDeg,
            ),
        )
    }

    val first = details.getOrNull(0)
    val third = details.getOrNull(2)
    val fourth = details.getOrNull(3)
    val pressure = metrics.pressureHpa
    val visibility = metrics.visibilityKm
    val uv = metrics.uvIndex
    val daylightFraction = ((body.solarElevationDeg + 18.0) / 90.0).coerceIn(0.05, 1.0).toFloat()
    val pressureFraction = when {
        pressure == null -> 0f
        pressure >= 1000.0 -> 0.55f + ((pressure - 1000.0) / 200.0).coerceIn(0.0, 0.35).toFloat()
        else -> (pressure / 1000.0).coerceIn(0.05, 0.55).toFloat()
    }
    val humidity = metrics.humidityPct?.let { "湿度 ${it.roundToInt()}%" } ?: "湿度 —"
    val windText = body.wind?.displayText() ?: "—"
    val pressureCaption = "$humidity\n$windText"
    val visibilityCaption = visibility?.let {
        "能见度约 ${if (it >= 10) it.roundToInt().toString() else String.format(Locale.US, "%.1f", it)} km"
    } ?: third?.caption ?: "—"
    val uvValue = metrics.radiationLevel ?: fourth?.value ?: "—"
    val uvCaption = fourth?.caption ?: "云层遮蔽"
    return listOf(
        InstrumentCardSnapshot("日照与周期", first?.value ?: "—", first?.caption ?: "—", InstrumentVisual.HORIZON, daylightFraction),
        InstrumentCardSnapshot(
            "大气与气压",
            if (pressure != null) (metrics.pressureText ?: String.format(Locale.US, "%.0f hPa", pressure)) else "无大气",
            if (pressure != null) pressureCaption else "真空或极稀薄",
            InstrumentVisual.PRESSURE,
            pressureFraction,
        ),
        InstrumentCardSnapshot(
            "天气现象", body.condition, visibilityCaption, InstrumentVisual.SCALE,
            (visibility?.div(50.0)?.toFloat() ?: 0.4f).coerceIn(0.05f, 1f),
        ),
        InstrumentCardSnapshot(
            "辐射与紫外线", uvValue, uvCaption, InstrumentVisual.SCALE,
            ((uv ?: 5.0) / 12.0).toFloat().coerceIn(0.05f, 1f), segments = 5,
        ),
    )
}
