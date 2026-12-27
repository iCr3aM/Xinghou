package com.xinghou.core.domain.climate

import com.xinghou.core.domain.alerts.AlertEngine
import com.xinghou.core.model.AlertInput
import com.xinghou.core.model.AtmosphericMetrics
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import com.xinghou.core.model.DayActual
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo
import com.xinghou.core.model.WindUnit
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 气候引擎的 R1.5 深化层：
 * 统一为天气结果补上逐时 / 逐日风场、气压 / 湿度 / 能见度 / 辐射 / 降水指标、前一日实际值与预警输入。
 * 所有字段均可由气候参数确定性推导；没有依据的字段保持 null。
 */
internal object AtmosphericEnricher {

    fun enrich(
        spec: ClimateSpec,
        nowMillis: Long,
        snap: WeatherSnapshot,
        rawAt: (Long) -> WeatherSnapshot,
    ): WeatherSnapshot {
        val zone = ZoneId.systemDefault()
        val localDateTime = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val localHour = localDateTime.hour
        val parentId = inferParent(spec)

        val baseWind = baseWind(spec, snap)
        val currentWind = windAt(spec, snap, baseWind, localHour = localHour)

        val metrics = buildMetrics(spec, snap, currentWind, localHour, parentId)

        val hourly = snap.hourly.mapIndexed { index, point ->
            val k = index - 1
            val hour = ((localHour + k) % 24 + 24) % 24
            val wind = windAt(spec, snap, baseWind, localHour = localHour + k)
            val precip = point.precipitationProbabilityPct ?: metrics.precipProbabilityPct
            val mm = point.precipitationMm ?: 0.0
            point.copy(
                wind = wind,
                precipitationProbabilityPct = precip,
                precipitationMm = mm,
                cloudCoverPct = point.cloudCoverPct ?: cloudCoverFor(spec, snap, hour = hour),
            )
        }

        val forecast15 = snap.forecast15.map { day ->
            val wind = dailyWind(spec, snap, baseWind, day)
            day.copy(
                wind = wind,
                windText = day.windText?.takeIf { it.isNotBlank() } ?: wind.displayText(),
            )
        }
        val forecast = forecast15.take(snap.forecast.size.coerceAtLeast(1))

        val yesterday = buildYesterday(spec, snap, baseWind, nowMillis, rawAt)

        val alertInput = AlertInput(
            bodyId = spec.bodyId.ifBlank { "body" },
            parentBodyId = parentId,
            condition = snap.condition,
            temperatureC = snap.temperatureC,
            highC = snap.highC,
            lowC = snap.lowC,
            dustLevel = metrics.dustTau?.let { if (it >= 3.0) 1f else if (it >= 1.2) 0.6f else if (it >= 0.5) 0.3f else 0f },
            dustTau = metrics.dustTau,
            wind = currentWind,
            visibilityKm = metrics.visibilityKm,
            precipProbabilityPct = metrics.precipProbabilityPct,
            probabilityPct = null,
            solarElevationDeg = 90.0 - snap.astronomy.solarZenithDeg,
            localHour = localHour,
            periodPhase = null,
            forecastKind = "NORMAL",
            model = spec.model.name,
            elevationM = spec.elevationM,
            diurnalRangeK = (snap.highC - snap.lowC).toDouble().coerceAtLeast(0.0),
            precipMm = metrics.precipMm,
            pressureHpa = metrics.pressureHpa,
            uvIndex = metrics.uvIndex,
            radiationLevel = metrics.radiationLevel,
            yesterdayLowC = yesterday?.lowC,
            forecastHighsC = snap.forecast15.map { it.highC },
            forecastLowsC = snap.forecast15.map { it.lowC },
        )
        val alerts = AlertEngine.generate(alertInput, nowMillis)

        return snap.copy(
            hourly = hourly,
            forecast = forecast,
            forecast15 = forecast15,
            yesterday = yesterday,
            metrics = metrics,
            wind = currentWind,
            alertInput = alertInput,
            alerts = alerts,
        )
    }

    private fun inferParent(spec: ClimateSpec): String =
        spec.bodyId.substringBefore('_').ifBlank { spec.bodyId }

    private fun windLabelFor(spec: ClimateSpec, snap: WeatherSnapshot): String? = when (spec.model) {
        ClimateModelKind.SUN -> "太阳风 450 km/s"
        ClimateModelKind.MOON, ClimateModelKind.MERCURY -> "无风"
        ClimateModelKind.DEEP_SEA -> "洋流 0.2 m/s"
        ClimateModelKind.EXOPLANET -> "恒星风"
        ClimateModelKind.EQUILIBRIUM -> when {
            spec.bodyId == "exo_hd_189733b" -> "超音速风 2 km/s"
            snap.temperatureC >= 527 -> "高空风"
            else -> "云层环流"
        }
        ClimateModelKind.GIANT -> when (spec.bodyId.substringBefore('_')) {
            "jupiter" -> "纬向风 120 m/s"
            "saturn" -> "极区风 160 m/s"
            "uranus" -> "纬向风 90 m/s"
            "neptune" -> "超音速风 580 m/s"
            else -> "纬向风 100 m/s"
        }
        else -> null
    }

    private fun baseWind(spec: ClimateSpec, snap: WeatherSnapshot): WindInfo {
        val label = windLabelFor(spec, snap)
        if (label != null) {
            val unit = when {
                label.contains("km/s") -> WindUnit.KM_S
                label.contains("m/s") -> WindUnit.MPS
                else -> WindUnit.TEXT
            }
            val speed = Regex("\\d+(?:\\.\\d+)?").find(label)?.value?.toDoubleOrNull() ?: 0.0
            return WindInfo(speed = speed, unit = unit, directionDeg = null, label = label)
        }
        val base = spec.windBaseMps ?: when (spec.model) {
            ClimateModelKind.EARTH -> 2.8
            ClimateModelKind.MARS -> 7.4
            ClimateModelKind.VENUS -> 0.4
            ClimateModelKind.GIANT -> 100.0
            ClimateModelKind.PLUTO -> 1.2
            ClimateModelKind.DEEP_SEA -> 0.2
            else -> 0.0
        }
        val dir = spec.prevailingWindDeg
        return WindInfo(speed = base, unit = WindUnit.MPS, directionDeg = dir, label = null)
    }

    private fun windAt(
        spec: ClimateSpec,
        snap: WeatherSnapshot,
        base: WindInfo,
        localHour: Int,
    ): WindInfo {
        if (base.label != null) return base
        val variation = spec.windVariability.coerceIn(0.0, 0.8)
        val diurnal = if (spec.model == ClimateModelKind.EARTH || spec.model == ClimateModelKind.MARS) {
            0.5 + 0.5 * cos(2 * PI * (localHour - 14.0) / 24.0)
        } else {
            0.5
        }
        val modulated = base.speed * (1.0 + variation * (diurnal - 0.5) * 1.4)
        val speed = max(0.05, modulated.coerceAtMost(base.speed * (1.0 + variation)))
        val dirShift = ((variation * 30.0 * sin(2 * PI * localHour / 24.0)).roundToInt())
        val dir = base.directionDeg?.let { ((it + dirShift) % 360 + 360) % 360 }
        return WindInfo(speed = com.xinghou.core.model.WindMath.round1(speed), unit = WindUnit.MPS, directionDeg = dir)
    }

    private fun dailyWind(spec: ClimateSpec, snap: WeatherSnapshot, base: WindInfo, day: ForecastDay): WindInfo {
        if (base.label != null) return base
        return windAt(spec, snap, base, localHour = 14)
    }

    private fun cloudCoverFor(spec: ClimateSpec, snap: WeatherSnapshot, hour: Int): Int? {
        return when (spec.model) {
            ClimateModelKind.MOON, ClimateModelKind.MERCURY, ClimateModelKind.SUN,
            ClimateModelKind.EXOPLANET, ClimateModelKind.EQUILIBRIUM -> null
            else -> {
                val base = spec.cloudBasePct ?: 40.0
                val cond = snap.condition
                val adjusted = when {
                    cond.contains("雨") || cond.contains("雪") || cond.contains("降雪") -> 92.0
                    cond.contains("尘暴") || cond.contains("高尘") -> max(base, 80.0)
                    cond.contains("晴") && !cond.contains("云") -> base * 0.55
                    else -> base
                }
                adjusted.coerceIn(0.0, 100.0).roundToInt()
            }
        }
    }

    private fun buildMetrics(
        spec: ClimateSpec,
        snap: WeatherSnapshot,
        wind: WindInfo?,
        localHour: Int,
        parentId: String,
    ): AtmosphericMetrics {
        val pressure = pressureHpa(spec, snap, localHour)
        val humidity = humidityPct(spec, snap, localHour)
        val visibility = visibilityKm(spec, snap)
        val cloud = cloudCoverFor(spec, snap, localHour)
        val daylight = ((90.0 - snap.astronomy.solarZenithDeg + 6.0) / 12.0).coerceIn(0.0, 1.0)
        val uv = if (spec.model == ClimateModelKind.EARTH && (spec.uvBase ?: 5.0) > 0) {
            val base = spec.uvBase ?: 5.2
            val cloudFactor = 1.0 - (cloud ?: 40) * 0.006
            (base * daylight.pow(1.15) * cloudFactor.coerceIn(0.25, 1.0)).coerceIn(0.0, 13.0)
        } else null
        val precipProb = snap.forecast.firstOrNull()?.probability ?: defaultPrecipProb(spec, snap)
        val precipMm = when {
            spec.model == ClimateModelKind.EARTH -> {
                if (snap.condition.contains("雨") || snap.condition.contains("雪")) {
                    snap.hourly.mapNotNull { it.precipitationMm }.maxOrNull() ?: 0.0
                } else 0.0
            }
            // 玻璃雨为硅酸盐凝结物，不是地球水雨量；避免出现 0% 概率 + 2.6 mm 的矛盾。
            snap.condition.contains("玻璃雨") -> 0.0
            snap.condition.contains("雨") -> 2.6
            snap.condition.contains("雪") -> 1.8
            else -> 0.0
        }
        val radiation = radiationLevel(spec, snap, uv, cloud)
        val pressureText = pressure?.let { formatPressure(it) }
        return AtmosphericMetrics(
            pressureHpa = pressure,
            pressureText = pressureText,
            humidityPct = humidity,
            visibilityKm = visibility,
            uvIndex = uv?.let { com.xinghou.core.model.WindMath.round1(it) },
            radiationLevel = radiation,
            dustTau = snap.dustTau,
            precipProbabilityPct = precipProb,
            precipMm = precipMm,
            cloudCoverPct = cloud,
        )
    }

    private fun pressureHpa(spec: ClimateSpec, snap: WeatherSnapshot, localHour: Int): Double? = when (spec.model) {
        ClimateModelKind.MOON, ClimateModelKind.MERCURY, ClimateModelKind.SUN,
        ClimateModelKind.EXOPLANET, ClimateModelKind.EQUILIBRIUM -> null
        ClimateModelKind.EARTH -> {
            val base = spec.pressureBaseHpa ?: 1013.25
            (base + 1.1 * sin(2 * PI * localHour / 12.0)).coerceAtLeast(1.0)
        }
        ClimateModelKind.MARS -> {
            val base = spec.pressureBaseHpa ?: 610.0
            base * (1.0 + 0.05 * sin(2 * PI * localHour / 24.0))
        }
        else -> spec.pressureBaseHpa?.takeIf { it > 0.0 }
    }

    private fun humidityPct(spec: ClimateSpec, snap: WeatherSnapshot, localHour: Int): Double? {
        val base = spec.humidityBasePct ?: return null
        return if (spec.model == ClimateModelKind.EARTH) {
            (base + 7.0 * cos(2 * PI * (localHour - 4) / 24.0) + if (snap.condition.contains("雨") || snap.condition.contains("雪")) 12.0 else 0.0)
                .coerceIn(6.0, 98.0)
        } else {
            base.coerceIn(0.0, 100.0)
        }
    }

    private fun visibilityKm(spec: ClimateSpec, snap: WeatherSnapshot): Double? = when (spec.model) {
        ClimateModelKind.MARS -> ClimateEngine.marsVisibilityKm(snap.dustTau ?: 0.42)
        ClimateModelKind.EARTH -> {
            val base = when {
                snap.condition.contains("雨") -> 6.5
                snap.condition.contains("雪") -> 3.5
                snap.condition.contains("阴") -> 12.0
                else -> 24.0
            }
            base
        }
        ClimateModelKind.VENUS -> 2.0
        ClimateModelKind.PLUTO -> 25.0
        ClimateModelKind.GIANT -> 60.0
        ClimateModelKind.MOON, ClimateModelKind.MERCURY, ClimateModelKind.SUN,
        ClimateModelKind.DEEP_SEA, ClimateModelKind.EXOPLANET, ClimateModelKind.EQUILIBRIUM -> null
    }

    private fun defaultPrecipProb(spec: ClimateSpec, snap: WeatherSnapshot): Int? = when (spec.model) {
        ClimateModelKind.EARTH -> {
            when {
                snap.condition.contains("雨") || snap.condition.contains("雪") -> 75
                snap.condition.contains("阴") -> 35
                snap.condition.contains("多云") -> 20
                else -> max(3, ((spec.precipBaseProbPct ?: 12.0) * 0.6).roundToInt())
            }
        }
        ClimateModelKind.MARS -> 1
        ClimateModelKind.VENUS, ClimateModelKind.SUN, ClimateModelKind.MOON, ClimateModelKind.MERCURY,
        ClimateModelKind.DEEP_SEA, ClimateModelKind.EQUILIBRIUM -> 0
        ClimateModelKind.GIANT, ClimateModelKind.PLUTO, ClimateModelKind.EXOPLANET ->
            (spec.precipBaseProbPct ?: 5.0).roundToInt()
    }

    private fun radiationLevel(spec: ClimateSpec, snap: WeatherSnapshot, uv: Double?, cloud: Int?): String? = when (spec.model) {
        ClimateModelKind.EARTH -> {
            val value = uv ?: 0.0
            when {
                value >= 8.0 -> "UV 强"
                value >= 5.0 -> "UV 中等"
                value >= 3.0 -> "UV 弱"
                else -> "UV 极弱"
            }
        }
        ClimateModelKind.MARS -> if ((snap.dustTau ?: 0.0) >= 3.0) "UV 弱" else "UV 强"
        ClimateModelKind.VENUS -> "辐射 弱"
        ClimateModelKind.GIANT -> "辐射 弱"
        ClimateModelKind.PLUTO -> "辐射 极弱"
        ClimateModelKind.SUN -> "辐射 强"
        ClimateModelKind.MOON, ClimateModelKind.MERCURY -> "辐射 强"
        ClimateModelKind.DEEP_SEA -> "无紫外线"
        ClimateModelKind.EXOPLANET, ClimateModelKind.EQUILIBRIUM -> if ((cloud ?: 0) >= 85) "云层遮蔽" else "恒星辐射"
    }

    private fun buildYesterday(
        spec: ClimateSpec,
        snap: WeatherSnapshot,
        baseWind: WindInfo,
        nowMillis: Long,
        rawAt: (Long) -> WeatherSnapshot,
    ): DayActual? {
        val ySnap = runCatching { rawAt(nowMillis - 86_400_000L) }.getOrNull() ?: return null
        val yDay = ySnap.forecast15.firstOrNull() ?: ySnap.forecast.firstOrNull()
        val wind = if (baseWind.label != null) baseWind else windAt(spec, ySnap, baseWind, localHour = 14)
        return DayActual(
            dateText = yDay?.dateText ?: "",
            condition = ySnap.condition,
            glyph = ySnap.glyph,
            nightCondition = ySnap.nightCondition,
            nightGlyph = ySnap.nightGlyph,
            lowC = yDay?.lowC ?: ySnap.lowC,
            highC = yDay?.highC ?: ySnap.highC,
            lowK = yDay?.lowK,
            highK = yDay?.highK,
            wind = wind,
        )
    }

    private fun formatPressure(hpa: Double): String = when {
        hpa >= 1000.0 -> String.format(java.util.Locale.US, "%,.0f hPa", hpa)
        hpa >= 10.0 -> String.format(java.util.Locale.US, "%.1f hPa", hpa)
        else -> String.format(java.util.Locale.US, "%.2f hPa", hpa)
    }

    @Suppress("unused")
    private fun earthStandardPressure(elevationM: Double): Double =
        1013.25 * (1.0 - 2.25577e-5 * elevationM).coerceAtLeast(0.0).pow(5.2559)

    @Suppress("unused")
    private fun marsPressure(elevationM: Double): Double = 610.0 * exp(-elevationM / 10800.0)

    @Suppress("unused")
    private fun windDirFromText(text: String?): Int? = WindInfo.parse(text)?.directionDeg
}
