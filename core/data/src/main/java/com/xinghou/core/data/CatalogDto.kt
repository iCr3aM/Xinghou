package com.xinghou.core.data

import kotlinx.serialization.Serializable

@Serializable
internal data class CatalogDto(
    val schemaVersion: String,
    val catalogId: String,
    val defaultBodyId: String,
    val bodies: List<BodyDto>,
    val knowledge: List<KnowledgeDto> = emptyList(),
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
    val knowledgeIds: List<String> = emptyList(),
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
    val condition: String,
    val glyph: String,
    val lowC: Int,
    val highC: Int,
    val nightCondition: String? = null,
    val nightGlyph: String? = null,
    val aqiText: String? = null,
    val windText: String? = null,
)

@Serializable
internal data class HourlyDto(
    val timeLabel: String,
    val temperatureC: Int,
    val glyph: String,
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
)

@Serializable
internal data class KnowledgeDto(
    val id: String,
    val title: String,
    val subtitle: String,
    val body: String,
    val relatedBodyId: String? = null,
)