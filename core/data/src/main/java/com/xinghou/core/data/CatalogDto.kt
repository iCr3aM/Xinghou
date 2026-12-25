package com.xinghou.core.data

import kotlinx.serialization.Serializable

@Serializable
internal data class CatalogDto(
    val schemaVersion: String,
    val catalogId: String,
    val defaultBodyId: String,
    val bodies: List<BodyDto>,
)

@Serializable
internal data class BodyDto(
    val bodyId: String,
    val parentBodyId: String? = null,
    val parentNameZh: String? = null,
    val nameZh: String,
    val nameEn: String,
    val bodyType: String,
    val landable: Boolean,
    val primaryMetricLabel: String,
    val temperatureKind: String,
    val locationName: String,
    val condition: String,
    val temperatureC: Int,
    val highC: Int,
    val lowC: Int,
    val environmentPill: PillDto,
    val scene: SceneDto,
    val forecast: List<ForecastDayDto> = emptyList(),
    val forecast15: List<ForecastDayDto> = emptyList(),
    val hourly: List<HourlyDto> = emptyList(),
    val details: List<DetailMetricDto> = emptyList(),
    val advice: List<AdviceDto> = emptyList(),
    val climateSpec: ClimateSpecDto? = null,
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
    val specialSpec: SpecialSpecDto? = null,
    val surfaceGravityMps2: Double? = null,
    val solarDayHours: Double? = null,
    val siderealRotationHours: Double? = null,
    val distanceLy: Double? = null,
    val commDelayOneWaySecondsMin: Double? = null,
    val commDelayOneWaySecondsMax: Double? = null,
)

@Serializable
internal data class ClimateSpecDto(
    val model: String,
    val bodyId: String = "",
    val latitudeDeg: Double = 0.0,
    val longitudeEastDeg: Double = 0.0,
    val elevationM: Double = 0.0,
    val tau: Double = 0.42,
    val referenceTempK: Double = 0.0,
    val referencePressureBar: Double = 1.0,
    val reference01BarK: Double = 0.0,
    val latitudeAmpK: Double = 0.0,
    val earthBaseTempC: Double = 0.0,
    val earthBaseHighC: Double = 0.0,
    val earthBaseLowC: Double = 0.0,
    val dayNightAmpK: Double = 1.5,
    val tidallyLocked: Boolean = false,
    val orbitalPeriodDays: Double = 1.0,
    val prevailingWindDeg: Int? = null,
    val windBaseMps: Double? = null,
    val windVariability: Double? = null,
    val humidityBasePct: Double? = null,
    val precipBaseProbPct: Double? = null,
    val cloudBasePct: Double? = null,
    val uvBase: Double? = null,
    val pressureBaseHpa: Double? = null,
    val weatherSeed: Int? = null,
)

@Serializable
internal data class SpecialSpecDto(
    val pattern: String = "",
    val baseTempK: Double = 0.0,
    val swingK: Double = 0.0,
    val periodHours: Double = 24.0,
    val phaseOffset: Double = 0.0,
    val extremeHighK: Double? = null,
    val extremeLowK: Double? = null,
    val forecastKind: String = "DETERMINISTIC",
    val windText: String = "",
    val pillText: String = "",
    val pillKind: String = "RADIATION",
    val alertWord: String = "",
    val periodKind: String = "NONE",
    val orbitPeriodHours: Double? = null,
    val precessionPeriodHours: Double? = null,
    val eventRate: EventRateDto? = null,
)

@Serializable
internal data class EventRateDto(
    val mode: String,
    val ratePerDayMin: Double? = null,
    val ratePerDayMax: Double? = null,
    val referenceUrl: String = "",
    val calibrated: Boolean = false,
)

@Serializable
internal data class PillDto(
    val text: String,
    val kind: String,
)

@Serializable
internal data class SceneDto(
    val kind: String,
    val topColor: String,
    val midColor: String,
    val bottomColor: String,
    val contentTopColor: String,
    val contentBottomColor: String,
    val accentStartColor: String,
    val accentMidColor: String,
    val accentEndColor: String,
)

@Serializable
internal data class ForecastDayDto(
    val label: String,
    val dateText: String? = null,
    val condition: String,
    val glyph: String,
    val lowC: Int,
    val highC: Int,
    val nightCondition: String? = null,
    val nightGlyph: String? = null,
    val aqiText: String? = null,
    val windText: String? = null,
    val lowK: Double? = null,
    val highK: Double? = null,
    val probability: Int? = null,
)

@Serializable
internal data class HourlyDto(
    val timeLabel: String,
    val temperatureC: Int,
    val glyph: String,
    val temperatureK: Double? = null,
    val probability: Int? = null,
)

@Serializable
internal data class DetailMetricDto(
    val title: String,
    val value: String,
    val caption: String,
    val meterFraction: Float? = null,
)

@Serializable
internal data class AdviceDto(
    val label: String,
    val glyphKey: String = "dot",
    val icon: String? = null,
    val reason: String? = null,
    val detail: String? = null,
)
