package com.xinghou.core.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * 目录 DTO 紧凑二进制编解码：替代每次冷启动解析 1.28MB JSON。
 * 字段顺序与 [CatalogDto] 严格一一对应；任何字段增删必须同步修改编解码与版本号；
 * 解码失败（损坏/版本不一致）统一返回 null 回退 JSON 解析。
 */
internal object CatalogCodec {
    private const val MAGIC = 0x58484332 // "XHC2"
    private const val VERSION = 1

    fun encode(catalog: CatalogDto): ByteArray {
        val out = ByteArrayOutputStream(256 * 1024)
        DataOutputStream(out).use { d ->
            d.writeInt(MAGIC)
            d.writeInt(VERSION)
            d.writeStr(catalog.schemaVersion)
            d.writeStr(catalog.catalogId)
            d.writeStr(catalog.defaultBodyId)
            d.writeInt(catalog.bodies.size)
            for (b in catalog.bodies) d.writeBody(b)
        }
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): CatalogDto? = runCatching {
        DataInputStream(ByteArrayInputStream(bytes)).use { d ->
            if (d.readInt() != MAGIC || d.readInt() != VERSION) return null
            val schemaVersion = d.readStr()
            val catalogId = d.readStr()
            val defaultBodyId = d.readStr()
            val count = d.readCount()
            val bodies = ArrayList<BodyDto>(count)
            repeat(count) { bodies += d.readBody() }
            CatalogDto(schemaVersion, catalogId, defaultBodyId, bodies)
        }
    }.getOrNull()

    private fun DataOutputStream.writeStr(v: String) {
        val bytes = v.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readStr(): String {
        val size = readInt()
        require(size in 0..MAX_STRING_BYTES) { "bad string size $size" }
        val bytes = ByteArray(size)
        readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun DataInputStream.readCount(): Int {
        val count = readInt()
        require(count in 0..MAX_LIST_SIZE) { "bad list size $count" }
        return count
    }

    private fun DataOutputStream.writeNullableStr(v: String?) {
        writeBoolean(v != null)
        if (v != null) writeStr(v)
    }

    private fun DataInputStream.readNullableStr(): String? =
        if (readBoolean()) readStr() else null

    private fun DataOutputStream.writeNullableInt(v: Int?) {
        writeBoolean(v != null)
        if (v != null) writeInt(v)
    }

    private fun DataInputStream.readNullableInt(): Int? =
        if (readBoolean()) readInt() else null

    private fun DataOutputStream.writeNullableDouble(v: Double?) {
        writeBoolean(v != null)
        if (v != null) writeDouble(v)
    }

    private fun DataInputStream.readNullableDouble(): Double? =
        if (readBoolean()) readDouble() else null

    private fun DataOutputStream.writeNullableFloat(v: Float?) {
        writeBoolean(v != null)
        if (v != null) writeFloat(v)
    }

    private fun DataInputStream.readNullableFloat(): Float? =
        if (readBoolean()) readFloat() else null

    private fun DataOutputStream.writeBody(b: BodyDto) {
        writeStr(b.bodyId)
        writeNullableStr(b.parentBodyId)
        writeNullableStr(b.parentNameZh)
        writeStr(b.nameZh)
        writeStr(b.nameEn)
        writeStr(b.bodyType)
        writeBoolean(b.landable)
        writeStr(b.primaryMetricLabel)
        writeStr(b.temperatureKind)
        writeStr(b.locationName)
        writeStr(b.condition)
        writeInt(b.temperatureC)
        writeInt(b.highC)
        writeInt(b.lowC)
        writePill(b.environmentPill)
        writeScene(b.scene)
        writeForecastList(b.forecast)
        writeForecastList(b.forecast15)
        writeHourlyList(b.hourly)
        writeDetailList(b.details)
        writeAdviceList(b.advice)
        writeBoolean(b.climateSpec != null)
        b.climateSpec?.let { writeClimateSpec(it) }
        writeStr(b.parentNameEn)
        writeStr(b.category)
        writeStringList(b.aliases)
        writeStringList(b.tags)
        writeStr(b.shortNameZh)
        writeStr(b.subtitleZh)
        writeNullableDouble(b.extremeTemperatureK)
        writeNullableDouble(b.extremeHighK)
        writeNullableDouble(b.extremeLowK)
        writeStr(b.forecastKind)
        writeBoolean(b.specialSpec != null)
        b.specialSpec?.let { writeSpecialSpec(it) }
        writeNullableDouble(b.surfaceGravityMps2)
        writeNullableDouble(b.solarDayHours)
        writeNullableDouble(b.siderealRotationHours)
        writeNullableDouble(b.distanceLy)
        writeNullableDouble(b.commDelayOneWaySecondsMin)
        writeNullableDouble(b.commDelayOneWaySecondsMax)
    }

    private fun DataInputStream.readBody(): BodyDto {
        val bodyId = readStr()
        val parentBodyId = readNullableStr()
        val parentNameZh = readNullableStr()
        val nameZh = readStr()
        val nameEn = readStr()
        val bodyType = readStr()
        val landable = readBoolean()
        val primaryMetricLabel = readStr()
        val temperatureKind = readStr()
        val locationName = readStr()
        val condition = readStr()
        val temperatureC = readInt()
        val highC = readInt()
        val lowC = readInt()
        val environmentPill = readPill()
        val scene = readScene()
        val forecast = readForecastList()
        val forecast15 = readForecastList()
        val hourly = readHourlyList()
        val details = readDetailList()
        val advice = readAdviceList()
        val climateSpec = if (readBoolean()) readClimateSpec() else null
        val parentNameEn = readStr()
        val category = readStr()
        val aliases = readStringList()
        val tags = readStringList()
        val shortNameZh = readStr()
        val subtitleZh = readStr()
        val extremeTemperatureK = readNullableDouble()
        val extremeHighK = readNullableDouble()
        val extremeLowK = readNullableDouble()
        val forecastKind = readStr()
        val specialSpec = if (readBoolean()) readSpecialSpec() else null
        val surfaceGravityMps2 = readNullableDouble()
        val solarDayHours = readNullableDouble()
        val siderealRotationHours = readNullableDouble()
        val distanceLy = readNullableDouble()
        val commDelayOneWaySecondsMin = readNullableDouble()
        val commDelayOneWaySecondsMax = readNullableDouble()
        return BodyDto(
            bodyId = bodyId, parentBodyId = parentBodyId, parentNameZh = parentNameZh,
            nameZh = nameZh, nameEn = nameEn, bodyType = bodyType, landable = landable,
            primaryMetricLabel = primaryMetricLabel, temperatureKind = temperatureKind,
            locationName = locationName, condition = condition, temperatureC = temperatureC,
            highC = highC, lowC = lowC, environmentPill = environmentPill, scene = scene,
            forecast = forecast, forecast15 = forecast15, hourly = hourly, details = details,
            advice = advice, climateSpec = climateSpec, parentNameEn = parentNameEn,
            category = category, aliases = aliases, tags = tags, shortNameZh = shortNameZh,
            subtitleZh = subtitleZh, extremeTemperatureK = extremeTemperatureK,
            extremeHighK = extremeHighK, extremeLowK = extremeLowK, forecastKind = forecastKind,
            specialSpec = specialSpec, surfaceGravityMps2 = surfaceGravityMps2,
            solarDayHours = solarDayHours, siderealRotationHours = siderealRotationHours,
            distanceLy = distanceLy, commDelayOneWaySecondsMin = commDelayOneWaySecondsMin,
            commDelayOneWaySecondsMax = commDelayOneWaySecondsMax,
        )
    }

    private fun DataOutputStream.writePill(p: PillDto) {
        writeStr(p.text); writeStr(p.kind)
    }

    private fun DataInputStream.readPill(): PillDto = PillDto(readStr(), readStr())

    private fun DataOutputStream.writeScene(s: SceneDto) {
        writeStr(s.kind)
        writeStr(s.topColor); writeStr(s.midColor); writeStr(s.bottomColor)
        writeStr(s.contentTopColor); writeStr(s.contentBottomColor)
        writeStr(s.accentStartColor); writeStr(s.accentMidColor); writeStr(s.accentEndColor)
    }

    private fun DataInputStream.readScene(): SceneDto = SceneDto(
        kind = readStr(),
        topColor = readStr(), midColor = readStr(), bottomColor = readStr(),
        contentTopColor = readStr(), contentBottomColor = readStr(),
        accentStartColor = readStr(), accentMidColor = readStr(), accentEndColor = readStr(),
    )

    private fun DataOutputStream.writeForecastList(list: List<ForecastDayDto>) {
        writeInt(list.size)
        for (f in list) {
            writeStr(f.label)
            writeNullableStr(f.dateText)
            writeStr(f.condition)
            writeStr(f.glyph)
            writeInt(f.lowC); writeInt(f.highC)
            writeNullableStr(f.nightCondition)
            writeNullableStr(f.nightGlyph)
            writeNullableStr(f.aqiText)
            writeNullableStr(f.windText)
            writeNullableDouble(f.lowK)
            writeNullableDouble(f.highK)
            writeNullableInt(f.probability)
        }
    }

    private fun DataInputStream.readForecastList(): List<ForecastDayDto> {
        val n = readCount()
        return List(n) {
            ForecastDayDto(
                label = readStr(),
                dateText = readNullableStr(),
                condition = readStr(),
                glyph = readStr(),
                lowC = readInt(), highC = readInt(),
                nightCondition = readNullableStr(),
                nightGlyph = readNullableStr(),
                aqiText = readNullableStr(),
                windText = readNullableStr(),
                lowK = readNullableDouble(),
                highK = readNullableDouble(),
                probability = readNullableInt(),
            )
        }
    }

    private fun DataOutputStream.writeHourlyList(list: List<HourlyDto>) {
        writeInt(list.size)
        for (h in list) {
            writeStr(h.timeLabel)
            writeInt(h.temperatureC)
            writeStr(h.glyph)
            writeNullableDouble(h.temperatureK)
            writeNullableInt(h.probability)
        }
    }

    private fun DataInputStream.readHourlyList(): List<HourlyDto> {
        val n = readCount()
        return List(n) {
            HourlyDto(
                timeLabel = readStr(),
                temperatureC = readInt(),
                glyph = readStr(),
                temperatureK = readNullableDouble(),
                probability = readNullableInt(),
            )
        }
    }

    private fun DataOutputStream.writeDetailList(list: List<DetailMetricDto>) {
        writeInt(list.size)
        for (m in list) {
            writeStr(m.title); writeStr(m.value); writeStr(m.caption)
            writeNullableFloat(m.meterFraction)
        }
    }

    private fun DataInputStream.readDetailList(): List<DetailMetricDto> {
        val n = readCount()
        return List(n) {
            DetailMetricDto(readStr(), readStr(), readStr(), readNullableFloat())
        }
    }

    private fun DataOutputStream.writeAdviceList(list: List<AdviceDto>) {
        writeInt(list.size)
        for (a in list) {
            writeStr(a.label); writeStr(a.glyphKey); writeNullableStr(a.icon)
            writeNullableStr(a.reason); writeNullableStr(a.detail)
        }
    }

    private fun DataInputStream.readAdviceList(): List<AdviceDto> {
        val n = readCount()
        return List(n) {
            AdviceDto(readStr(), readStr(), readNullableStr(), readNullableStr(), readNullableStr())
        }
    }

    private fun DataOutputStream.writeStringList(list: List<String>) {
        writeInt(list.size)
        for (s in list) writeStr(s)
    }

    private fun DataInputStream.readStringList(): List<String> {
        val n = readCount()
        return List(n) { readStr() }
    }

    private fun DataOutputStream.writeClimateSpec(c: ClimateSpecDto) {
        writeStr(c.model); writeStr(c.bodyId)
        writeDouble(c.latitudeDeg); writeDouble(c.longitudeEastDeg); writeDouble(c.elevationM)
        writeDouble(c.tau); writeDouble(c.referenceTempK); writeDouble(c.referencePressureBar)
        writeDouble(c.reference01BarK); writeDouble(c.latitudeAmpK)
        writeDouble(c.earthBaseTempC); writeDouble(c.earthBaseHighC); writeDouble(c.earthBaseLowC)
        writeDouble(c.dayNightAmpK); writeBoolean(c.tidallyLocked); writeDouble(c.orbitalPeriodDays)
        writeNullableInt(c.prevailingWindDeg)
        writeNullableDouble(c.windBaseMps)
        writeNullableDouble(c.windVariability)
        writeNullableDouble(c.humidityBasePct)
        writeNullableDouble(c.precipBaseProbPct)
        writeNullableDouble(c.cloudBasePct)
        writeNullableDouble(c.uvBase)
        writeNullableDouble(c.pressureBaseHpa)
        writeNullableInt(c.weatherSeed)
    }

    private fun DataInputStream.readClimateSpec(): ClimateSpecDto = ClimateSpecDto(
        model = readStr(), bodyId = readStr(),
        latitudeDeg = readDouble(), longitudeEastDeg = readDouble(), elevationM = readDouble(),
        tau = readDouble(), referenceTempK = readDouble(), referencePressureBar = readDouble(),
        reference01BarK = readDouble(), latitudeAmpK = readDouble(),
        earthBaseTempC = readDouble(), earthBaseHighC = readDouble(), earthBaseLowC = readDouble(),
        dayNightAmpK = readDouble(), tidallyLocked = readBoolean(), orbitalPeriodDays = readDouble(),
        prevailingWindDeg = readNullableInt(),
        windBaseMps = readNullableDouble(),
        windVariability = readNullableDouble(),
        humidityBasePct = readNullableDouble(),
        precipBaseProbPct = readNullableDouble(),
        cloudBasePct = readNullableDouble(),
        uvBase = readNullableDouble(),
        pressureBaseHpa = readNullableDouble(),
        weatherSeed = readNullableInt(),
    )

    private fun DataOutputStream.writeSpecialSpec(s: SpecialSpecDto) {
        writeStr(s.pattern); writeDouble(s.baseTempK); writeDouble(s.swingK)
        writeDouble(s.periodHours); writeDouble(s.phaseOffset)
        writeNullableDouble(s.extremeHighK); writeNullableDouble(s.extremeLowK)
        writeStr(s.forecastKind); writeStr(s.windText); writeStr(s.pillText)
        writeStr(s.pillKind); writeStr(s.alertWord); writeStr(s.periodKind)
        writeNullableDouble(s.orbitPeriodHours)
        writeNullableDouble(s.precessionPeriodHours)
        writeBoolean(s.eventRate != null)
        s.eventRate?.let { e ->
            writeStr(e.mode)
            writeNullableDouble(e.ratePerDayMin)
            writeNullableDouble(e.ratePerDayMax)
            writeStr(e.referenceUrl)
            writeBoolean(e.calibrated)
        }
    }

    private fun DataInputStream.readSpecialSpec(): SpecialSpecDto {
        val pattern = readStr()
        val baseTempK = readDouble(); val swingK = readDouble()
        val periodHours = readDouble(); val phaseOffset = readDouble()
        val extremeHighK = readNullableDouble(); val extremeLowK = readNullableDouble()
        val forecastKind = readStr(); val windText = readStr(); val pillText = readStr()
        val pillKind = readStr(); val alertWord = readStr(); val periodKind = readStr()
        val orbitPeriodHours = readNullableDouble()
        val precessionPeriodHours = readNullableDouble()
        val eventRate = if (readBoolean()) {
            EventRateDto(
                mode = readStr(),
                ratePerDayMin = readNullableDouble(),
                ratePerDayMax = readNullableDouble(),
                referenceUrl = readStr(),
                calibrated = readBoolean(),
            )
        } else null
        return SpecialSpecDto(
            pattern = pattern, baseTempK = baseTempK, swingK = swingK,
            periodHours = periodHours, phaseOffset = phaseOffset,
            extremeHighK = extremeHighK, extremeLowK = extremeLowK,
            forecastKind = forecastKind, windText = windText, pillText = pillText,
            pillKind = pillKind, alertWord = alertWord, periodKind = periodKind,
            orbitPeriodHours = orbitPeriodHours, precessionPeriodHours = precessionPeriodHours,
            eventRate = eventRate,
        )
    }

    private const val MAX_STRING_BYTES = 1_000_000
    private const val MAX_LIST_SIZE = 10_000
}
