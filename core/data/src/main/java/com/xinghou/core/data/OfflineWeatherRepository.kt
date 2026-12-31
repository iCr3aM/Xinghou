package com.xinghou.core.data

import android.content.Context
import com.xinghou.core.domain.advice.AdviceEngine
import com.xinghou.core.domain.alerts.AlertEngine
import com.xinghou.core.domain.climate.ClimateEngine
import com.xinghou.core.domain.climate.SpecialWeatherEngine
import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import com.xinghou.core.model.DetailMetric
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.EventRateSpec
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.SpecialSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** 本地偏好抽象，由 app 层用 SharedPreferences 实现。 */
interface UserPreferences {
    fun loadSelectedBody(): String?
    fun saveSelectedBody(bodyId: String)
    fun loadSavedBodies(): List<String>?
    fun saveSavedBodies(bodyIds: List<String>)
    fun loadTemperatureUnit(): String?
    fun saveTemperatureUnit(unit: String)
    fun loadAlertRemindersEnabled(): Boolean
    fun saveAlertRemindersEnabled(enabled: Boolean)
}

/**
 * 离线天气仓库：在 IO 调度加载一次精选目的地目录，按当前 UTC 用纯 Kotlin
 * 天文与气候引擎叠加物理一致的天气读数；无网络权限、无外部数据源。
 */
class OfflineWeatherRepository(
    context: Context,
    json: Json,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val preferences: UserPreferences? = null,
) : WeatherRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val catalogState = MutableStateFlow<CatalogDto?>(null)
    private val bodiesFlow = MutableStateFlow<List<CelestialBody>>(emptyList())
    /** 两段式首屏：先发布选中目的地天气，其余已保存目的地由后台预热后增量回写。 */
    private val displayBodies = MutableStateFlow<List<CelestialBody>>(emptyList())
    private val readyState = MutableStateFlow(false)
    private val selectedBodyId = MutableStateFlow("")
    private val savedBodyIds = MutableStateFlow<List<String>>(emptyList())
    private val clockTick = MutableStateFlow(clock())

    private val weatherCache = mutableMapOf<Pair<String, Long>, CelestialBody>()
    private val alertMemory = mutableMapOf<String, Map<String, com.xinghou.core.model.WeatherAlert>>()
    private val ready = CompletableDeferred<Unit>()

    init {
        scope.launch {
            try {
                val catalog = CatalogAssetLoader.load(context, json)
                val domainBodies = catalog.bodies.map { it.toDomain() }
                bodiesFlow.value = domainBodies
                displayBodies.value = domainBodies
                val available = domainBodies.map { it.id }.toSet()
                val persisted = preferences?.loadSelectedBody()
                val initial = when {
                    persisted != null && persisted in available -> persisted
                    else -> catalog.defaultBodyId
                }
                val saved = SavedDestinations.ensureContains(
                    SavedDestinations.normalize(preferences?.loadSavedBodies(), available),
                    available,
                    initial,
                )
                savedBodyIds.value = saved
                selectedBodyId.value = initial
                preferences?.saveSavedBodies(saved)
                catalogState.value = catalog
                // 第一段：先算选中目的地并立即发布，首页可交互后其余已保存目的地由后台补齐。
                val now = clockTick.value
                val initialBase = domainBodies.firstOrNull { it.id == initial }
                val initialWeather = initialBase?.let { bodyWithWeather(it, now) }
                if (initialWeather != null) {
                    displayBodies.value = domainBodies.map { if (it.id == initial) initialWeather else it }
                }
                readyState.value = true
            } finally {
                ready.complete(Unit)
            }
            // 第二段：后台预热/周期刷新所有已保存目的地，不阻塞首页首帧。
            scope.launch {
                combine(savedBodyIds, clockTick) { ids, now -> ids to now }
                    .collectLatest { (ids, now) -> refreshSavedWeather(ids, now) }
            }
            while (isActive) {
                delay(60_000L)
                clockTick.value = clock()
            }
        }
    }

    private fun refreshSavedWeather(ids: List<String>, now: Long) {
        if (ids.isEmpty()) return
        val baseById = bodiesFlow.value.associateBy { it.id }
        val updated = HashMap<String, CelestialBody>(ids.size)
        for (id in ids) {
            val base = baseById[id] ?: continue
            updated[id] = bodyWithWeather(base, now)
        }
        if (updated.isEmpty()) return
        displayBodies.value = bodiesFlow.value.map { body -> updated[body.id] ?: body }
    }

    override fun observeBodies(): Flow<List<CelestialBody>> = displayBodies

    override fun observeReady(): Flow<Boolean> = readyState

    override fun observeSelectedBody(): Flow<CelestialBody?> =
        combine(bodiesFlow, selectedBodyId, clockTick) { bodies, selectedId, now ->
            val target = bodies.firstOrNull { it.id == selectedId } ?: bodies.firstOrNull() ?: return@combine null
            bodyWithWeather(target, now)
        }.flowOn(Dispatchers.Default)

    override fun observeSavedBodyIds(): Flow<List<String>> = savedBodyIds

    override suspend fun selectBody(bodyId: String) {
        ready.await()
        if (bodiesFlow.value.any { it.id == bodyId }) {
            selectedBodyId.value = bodyId
            preferences?.saveSelectedBody(bodyId)
        }
    }

    override suspend fun addSavedBody(bodyId: String) {
        val available = bodiesFlow.value.map { it.id }.toSet()
        val updated = SavedDestinations.add(savedBodyIds.value, available, bodyId)
        if (updated != savedBodyIds.value) {
            savedBodyIds.value = updated
            preferences?.saveSavedBodies(updated)
        }
    }

    override suspend fun removeSavedBody(bodyId: String) {
        val current = savedBodyIds.value
        val updated = SavedDestinations.remove(current, bodyId)
        if (updated == current) return
        savedBodyIds.value = updated
        preferences?.saveSavedBodies(updated)
        if (selectedBodyId.value == bodyId) {
            val neighbor = SavedDestinations.neighborAfterRemoval(current, bodyId, bodyId)
                ?: updated.firstOrNull()
                ?: return
            selectedBodyId.value = neighbor
            preferences?.saveSelectedBody(neighbor)
        }
    }

    override suspend fun resetSavedBodies() {
        val available = bodiesFlow.value.map { it.id }.toSet()
        val defaults = SavedDestinations.normalize(null, available)
        if (defaults.isEmpty()) return
        savedBodyIds.value = defaults
        preferences?.saveSavedBodies(defaults)
        val target = defaults.first()
        selectedBodyId.value = target
        preferences?.saveSelectedBody(target)
    }

    override suspend fun refreshEarth(): Result<Unit> {
        clockTick.value = clock()
        return Result.success(Unit)
    }

    override fun computeBodyWeather(bodyId: String, epochMillis: Long): CelestialBody? {
        val base = bodiesFlow.value.firstOrNull { it.id == bodyId } ?: return null
        return bodyWithWeather(base, epochMillis)
    }

    override suspend fun snapshotSavedBodies(epochMillis: Long): List<CelestialBody> {
        ready.await()
        val bodies = bodiesFlow.value
        val ids = (savedBodyIds.value + selectedBodyId.value).filter { it.isNotBlank() }.distinct()
        return ids.mapNotNull { id ->
            bodies.firstOrNull { it.id == id }?.let { bodyWithWeather(it, epochMillis) }
        }
    }

    override suspend fun snapshotSelectedBody(epochMillis: Long): CelestialBody? {
        ready.await()
        val base = bodiesFlow.value.firstOrNull { it.id == selectedBodyId.value } ?: return null
        return bodyWithWeather(base, epochMillis)
    }

    @Synchronized
    private fun bodyWithWeather(base: CelestialBody, now: Long): CelestialBody {
        val key = base.id to now
        weatherCache[key]?.let { return it }
        if (weatherCache.size > 256) weatherCache.clear()
        if (base.climateSpec == null && SpecialWeatherEngine.profileFor(base.id) != null) {
            val computed = SpecialWeatherEngine.compute(base, now)
            return cacheWithStableAlerts(key, base.id, computed)
        }
        val spec = base.climateSpec ?: return base
        val snapshot = ClimateEngine.compute(spec, now)
        val dustTau = snapshot.dustTau
        val sunriseText = snapshot.sunriseSunsetText
        val details = base.details.mapIndexed { index, metric ->
            when {
                index == 0 && sunriseText != null && metric.title == "日照与周期" ->
                    metric.copy(value = sunriseText)
                index == 2 && dustTau != null && metric.title == "天气现象" ->
                    metric.copy(
                        value = snapshot.condition,
                        caption = "尘光学厚度 ${String.format("%.1f", dustTau)}",
                    )
                index == 3 && dustTau != null && metric.title == "辐射与紫外线" ->
                    metric.copy(
                        value = if (dustTau >= 3.0) "UV 弱" else "UV 强",
                        caption = if (dustTau >= 3.0) "尘幕遮蔽" else "注意遮蔽",
                    )
                else -> metric
            }
        }
        val pillText = snapshot.pillText
        val pillKind = snapshot.pillKind
        val pill = if (pillText != null && pillKind != null) {
            base.environmentPill.copy(text = pillText, kind = pillKind)
        } else {
            base.environmentPill
        }
        val advice = AdviceEngine.advise(
            spec = spec,
            snapshot = snapshot,
            parentBodyId = base.parentBodyId,
            bodyId = base.id,
            landable = base.landable,
        ).ifEmpty { base.advice }
        val updated = base.copy(
            environmentPill = pill,
            temperatureC = snapshot.temperatureC,
            highC = snapshot.highC,
            lowC = snapshot.lowC,
            condition = snapshot.condition,
            forecast = snapshot.forecast,
            forecast15 = snapshot.forecast15,
            hourly = snapshot.hourly,
            details = details,
            advice = advice,
            solarElevationDeg = 90.0 - snapshot.astronomy.solarZenithDeg,
            solarAzimuthDeg = snapshot.astronomy.solarAzimuthDeg,
            metrics = snapshot.metrics,
            wind = snapshot.wind ?: WindInfo.parse(snapshot.forecast.firstOrNull()?.windText),
            yesterday = snapshot.yesterday,
            alerts = snapshot.alerts,
        )
        return cacheWithStableAlerts(key, base.id, updated)
    }

    private fun cacheWithStableAlerts(
        key: Pair<String, Long>,
        bodyId: String,
        computed: CelestialBody,
    ): CelestialBody {
        val previous = alertMemory[bodyId].orEmpty()
        val stable = AlertEngine.stabilize(computed.alerts, previous)
        alertMemory[bodyId] = stable.associateBy { it.dedupeKey }
        val result = computed.copy(alerts = stable)
        weatherCache[key] = result
        return result
    }
}

private fun ForecastDayDto.toForecastDay(): ForecastDay = ForecastDay(
    label = label,
    dateText = dateText.orEmpty(),
    condition = condition,
    glyph = WeatherGlyphKind.valueOf(glyph),
    lowC = lowC,
    highC = highC,
    nightCondition = nightCondition ?: condition,
    nightGlyph = nightGlyph?.let { WeatherGlyphKind.valueOf(it) } ?: WeatherGlyphKind.valueOf(glyph),
    aqiText = aqiText,
    windText = windText,
    lowK = lowK,
    highK = highK,
    probability = probability,
)

private fun legacyAdviceIcon(glyphKey: String): AdviceIcon = when (glyphKey) {
    "coat", "thermo" -> AdviceIcon.THERMO
    "shield", "book" -> AdviceIcon.SHIELD
    "sun" -> AdviceIcon.SUN
    "wind" -> AdviceIcon.WIND
    "dust" -> AdviceIcon.DUST
    else -> AdviceIcon.OBSERVE
}

private fun ClimateSpecDto.toClimateSpec(locationId: String): ClimateSpec = ClimateSpec(
    model = ClimateModelKind.valueOf(model),
    // SUN 以观测区域区分本影和活动区，其余模型按母体标识选择自转与大气。
    bodyId = if (model == ClimateModelKind.SUN.name) locationId else bodyId,
    latitudeDeg = latitudeDeg,
    longitudeEastDeg = longitudeEastDeg,
    elevationM = elevationM,
    tau = tau,
    referenceTempK = referenceTempK,
    referencePressureBar = referencePressureBar,
    reference01BarK = reference01BarK,
    latitudeAmpK = latitudeAmpK,
    earthBaseTempC = earthBaseTempC,
    earthBaseHighC = earthBaseHighC,
    earthBaseLowC = earthBaseLowC,
    dayNightAmpK = dayNightAmpK,
    tidallyLocked = tidallyLocked,
    orbitalPeriodDays = orbitalPeriodDays,
    prevailingWindDeg = prevailingWindDeg,
    windBaseMps = windBaseMps,
    windVariability = windVariability ?: 0.25,
    humidityBasePct = humidityBasePct,
    precipBaseProbPct = precipBaseProbPct,
    cloudBasePct = cloudBasePct,
    uvBase = uvBase,
    pressureBaseHpa = pressureBaseHpa,
    weatherSeed = weatherSeed,
)

private fun SpecialSpecDto.toSpecialSpec(): SpecialSpec = SpecialSpec(
    pattern = pattern,
    baseTempK = baseTempK,
    swingK = swingK,
    periodHours = periodHours,
    phaseOffset = phaseOffset,
    extremeHighK = extremeHighK ?: baseTempK,
    extremeLowK = extremeLowK ?: baseTempK,
    forecastKind = forecastKind,
    windText = windText,
    pillText = pillText,
    pillKind = runCatching { PillKind.valueOf(pillKind) }.getOrDefault(PillKind.RADIATION),
    alertWord = alertWord,
    periodKind = periodKind,
    orbitPeriodHours = orbitPeriodHours,
    precessionPeriodHours = precessionPeriodHours,
    eventRate = eventRate?.let {
        EventRateSpec(
            mode = it.mode,
            ratePerDayMin = it.ratePerDayMin,
            ratePerDayMax = it.ratePerDayMax,
            referenceUrl = it.referenceUrl,
            calibrated = it.calibrated,
        )
    },
)

internal fun BodyDto.toDomain(): CelestialBody = CelestialBody(
    id = bodyId,
    parentBodyId = parentBodyId ?: bodyId,
    parentNameZh = parentNameZh ?: nameZh,
    parentNameEn = parentNameEn,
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
            temperatureK = it.temperatureK,
            probability = it.probability,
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
        LifeAdvice(
            label = it.label,
            glyphKey = it.glyphKey,
            icon = it.icon?.let { name -> runCatching { AdviceIcon.valueOf(name) }.getOrNull() }
                ?: legacyAdviceIcon(it.glyphKey),
            reason = it.reason.orEmpty(),
            detail = it.detail.orEmpty(),
        )
    },
    climateSpec = climateSpec?.toClimateSpec(bodyId),
    specialSpec = specialSpec?.toSpecialSpec(),
    category = category,
    aliases = aliases,
    tags = tags,
    shortNameZh = shortNameZh,
    subtitleZh = subtitleZh,
    extremeTemperatureK = extremeTemperatureK,
    extremeHighK = extremeHighK,
    extremeLowK = extremeLowK,
    forecastKind = forecastKind,
    surfaceGravityMps2 = surfaceGravityMps2,
    solarDayHours = solarDayHours,
    siderealRotationHours = siderealRotationHours,
    distanceLy = distanceLy,
    commDelayOneWaySecondsMin = commDelayOneWaySecondsMin,
    commDelayOneWaySecondsMax = commDelayOneWaySecondsMax,
)
