package com.xinghou.core.data

import android.content.Context
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DetailMetric
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.WeatherGlyphKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json

/**
 * 现阶段只读取 APK 内的离线示例目录。
 * 后续接入地球实时源时，在 domain 层组合 LocalWeatherDataSource + RemoteWeatherDataSource，
 * 保留本类作为 non-Earth 与离线回退数据源。
 */
class OfflineWeatherRepository(
    context: Context,
    json: Json,
) : WeatherRepository {
    private val catalog: CatalogDto = CatalogAssetLoader.load(context, json)
    private val bodiesFlow: StateFlow<List<CelestialBody>> =
        MutableStateFlow(catalog.bodies.map { it.toDomain() })
    private val selectedBodyId = MutableStateFlow(catalog.defaultBodyId)

    override fun observeBodies(): Flow<List<CelestialBody>> = bodiesFlow

    override fun observeSelectedBody(): Flow<CelestialBody?> =
        combine(bodiesFlow, selectedBodyId) { bodies, id ->
            bodies.firstOrNull { it.id == id } ?: bodies.firstOrNull()
        }

    override suspend fun selectBody(bodyId: String) {
        if (bodiesFlow.value.any { it.id == bodyId }) {
            selectedBodyId.value = bodyId
        }
    }

    override suspend fun refreshEarth(): Result<Unit> = Result.success(Unit)
}

private fun ForecastDayDto.toForecastDay(): ForecastDay = ForecastDay(
    label = label,
    condition = condition,
    glyph = WeatherGlyphKind.valueOf(glyph),
    lowC = lowC,
    highC = highC,
    nightCondition = nightCondition ?: condition,
    nightGlyph = nightGlyph?.let { WeatherGlyphKind.valueOf(it) } ?: WeatherGlyphKind.valueOf(glyph),
    aqiText = aqiText,
    windText = windText,
)

private fun BodyDto.toDomain(): CelestialBody = CelestialBody(
    id = bodyId,
    parentBodyId = parentBodyId ?: bodyId,
    parentNameZh = parentNameZh ?: nameZh,
    nameZh = nameZh,
    nameEn = nameEn,
    bodyType = BodyType.valueOf(bodyType),
    landable = landable,
    primaryMetricLabel = primaryMetricLabel,
    temperatureKind = TemperatureKind.valueOf(temperatureKind),
    locationName = locationName,
    condition = condition,
    temperatureC = temperatureC,
    highC = highC,
    lowC = lowC,
    environmentPill = EnvironmentPill(
        text = environmentPill.text,
        kind = PillKind.valueOf(environmentPill.kind),
    ),
    scene = SceneSpec(
        kind = SceneKind.valueOf(scene.kind),
        topColor = parseHexColor(scene.topColor),
        midColor = parseHexColor(scene.midColor),
        bottomColor = parseHexColor(scene.bottomColor),
        contentTopColor = parseHexColor(scene.contentTopColor),
        contentBottomColor = parseHexColor(scene.contentBottomColor),
        accentStartColor = parseHexColor(scene.accentStartColor),
        accentMidColor = parseHexColor(scene.accentMidColor),
        accentEndColor = parseHexColor(scene.accentEndColor),
    ),
    forecast = forecast.map { it.toForecastDay() },
    forecast15 = (if (forecast15.isNotEmpty()) forecast15 else forecast).map { it.toForecastDay() },
    hourly = hourly.map {
        HourlyPoint(
            timeLabel = it.timeLabel,
            temperatureC = it.temperatureC,
            glyph = WeatherGlyphKind.valueOf(it.glyph),
        )
    },
    details = details.map {
        DetailMetric(
            title = it.title,
            value = it.value,
            caption = it.caption,
            meterFraction = it.meterFraction,
        )
    },
    advice = advice.map {
        LifeAdvice(label = it.label, glyphKey = it.glyphKey)
    },
    knowledgeIds = knowledgeIds,
)