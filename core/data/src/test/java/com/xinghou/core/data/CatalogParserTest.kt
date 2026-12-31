package com.xinghou.core.data

import com.xinghou.core.model.PillKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class CatalogParserTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun assetFile(name: String): File {
        val moduleDir = System.getProperty("xinghou.module.dir")?.let(::File)
        val candidates = buildList {
            if (moduleDir != null) add(File(moduleDir, "src/main/assets/$name"))
            var dir: File? = File("").absoluteFile
            while (dir != null) {
                add(File(dir, "src/main/assets/$name"))
                add(File(dir, "core/data/src/main/assets/$name"))
                dir = dir.parentFile
            }
        }
        return candidates.firstOrNull { it.isFile }
            ?: error("找不到目录资源 $name（cwd=${File("").absolutePath}, module=$moduleDir）")
    }

    private fun readAsset(name: String): String = assetFile(name).readText(Charsets.UTF_8)

    private fun parseBase(): CatalogDto =
        parseCatalogJson(json, readAsset(CatalogAssetLoader.CATALOG_ASSET_PATH))

    private fun parseSpecial(): CatalogDto =
        parseCatalogJson(json, readAsset(CatalogAssetLoader.SPECIAL_CATALOG_ASSET_PATH))

    private fun parseMerged(): CatalogDto = mergeCatalogs(parseBase(), parseSpecial())

    @Test
    fun baseAndSpecialCatalogsParseAndMergeWithUniqueIds() {
        val base = parseBase()
        val special = parseSpecial()
        assertEquals(98, base.bodies.size)
        assertEquals(56, special.bodies.size)
        assertEquals("mars_029", base.defaultBodyId)
        assertEquals("bh_sgr_a", special.defaultBodyId)

        val merged = mergeCatalogs(base, special)
        assertEquals(154, merged.bodies.size)
        val ids = merged.bodies.map { it.bodyId }
        assertEquals("目录 bodyId 必须唯一", ids.size, ids.toSet().size)
        assertTrue(merged.bodies.any { it.bodyId == base.defaultBodyId })
        assertTrue(merged.bodies.any { it.bodyId == special.defaultBodyId })

        val baseOnly = mergeCatalogs(base, null)
        assertEquals(98, baseOnly.bodies.size)
        assertEquals(base, baseOnly)
    }

    @Test
    fun earthShortNamesKeepEarthPrefixAndDeepSpaceNamesStayShort() {
        val bodies = parseMerged().bodies.map { it.toDomain() }.associateBy { it.id }
        val earthShortNameLocations = listOf(
            "earth_in_salah" to "地球 因萨拉赫",
            "earth_south_pole" to "地球 南极点",
            "earth_vostok" to "地球 东方站",
            "earth_north_pole" to "地球 北极点",
            "earth_longyearbyen" to "地球 朗伊尔城",
            "earth_manaus" to "地球 马瑙斯",
            "earth_bengal" to "地球 恒河三角洲",
            "earth_yakutsk" to "地球 雅库茨克",
            "earth_ushuaia" to "地球 乌斯怀亚",
        )
        for ((id, expected) in earthShortNameLocations) {
            assertEquals(id, expected, bodies.getValue(id).displayTitle)
        }
        assertEquals("WASP-76b", bodies.getValue("wasp_76b").displayTitle)
        assertEquals("M87*", bodies.getValue("bh_m87").displayTitle)
        assertEquals("地球 珠穆朗玛峰", bodies.getValue("earth_everest").displayTitle)
    }

    @Test
    fun requiredFieldsPresentForEveryBody() {
        val base = parseBase()
        val special = parseSpecial()
        val all = base.bodies + special.bodies
        val hex = Regex("^#[0-9A-Fa-f]{6}$")
        all.forEach { body ->
            val requiredText = mapOf(
                "bodyId" to body.bodyId,
                "nameZh" to body.nameZh,
                "nameEn" to body.nameEn,
                "bodyType" to body.bodyType,
                "primaryMetricLabel" to body.primaryMetricLabel,
                "temperatureKind" to body.temperatureKind,
                "locationName" to body.locationName,
                "condition" to body.condition,
                "environmentPill.text" to body.environmentPill.text,
                "environmentPill.kind" to body.environmentPill.kind,
            )
            requiredText.forEach { (field, value) ->
                assertTrue("${body.bodyId} 缺少必填字段 $field", value.isNotBlank())
            }
            assertNotNull("${body.bodyId} 环境胶囊类型无法识别", PillKind.entries.firstOrNull { it.name == body.environmentPill.kind })
            val colors = listOf(
                body.scene.topColor, body.scene.midColor, body.scene.bottomColor,
                body.scene.contentTopColor, body.scene.contentBottomColor,
                body.scene.accentStartColor, body.scene.accentMidColor, body.scene.accentEndColor,
            )
            colors.forEach { color ->
                assertTrue("${body.bodyId} 场景色非法: $color", hex.matches(color))
            }
            assertTrue("${body.bodyId} 缺少 details", body.details.isNotEmpty())
        }
        base.bodies.forEach { body ->
            assertEquals("${body.bodyId} forecast 应为 3 日", 3, body.forecast.size)
            assertEquals("${body.bodyId} forecast15 应为 15 日", 15, body.forecast15.size)
            assertEquals("${body.bodyId} hourly 应为 25 小时", 25, body.hourly.size)
            assertTrue("${body.bodyId} 缺少 advice", body.advice.isNotEmpty())
            assertNotNull("${body.bodyId} 缺少 climateSpec", body.climateSpec)
        }
    }

    @Test
    fun environmentSixFieldsParseForEveryBody() {
        val keys = listOf(
            "surfaceGravityMps2",
            "solarDayHours",
            "siderealRotationHours",
            "distanceLy",
            "commDelayOneWaySecondsMin",
            "commDelayOneWaySecondsMax",
        )
        val rawBodies = listOf(
            CatalogAssetLoader.CATALOG_ASSET_PATH,
            CatalogAssetLoader.SPECIAL_CATALOG_ASSET_PATH,
        ).flatMap { path ->
            json.parseToJsonElement(readAsset(path)).jsonObject["bodies"]!!.jsonArray
        }
        val dtos = parseMerged().bodies
        assertEquals(154, rawBodies.size)
        assertEquals(154, dtos.size)
        rawBodies.forEachIndexed { index, element ->
            val raw = element.jsonObject
            val dto = dtos[index]
            keys.forEach { key ->
                assertTrue("${dto.bodyId} 缺少环境字段 $key", raw.containsKey(key))
                val expected = (raw[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.doubleOrNull
                val actual = when (key) {
                    "surfaceGravityMps2" -> dto.surfaceGravityMps2
                    "solarDayHours" -> dto.solarDayHours
                    "siderealRotationHours" -> dto.siderealRotationHours
                    "distanceLy" -> dto.distanceLy
                    "commDelayOneWaySecondsMin" -> dto.commDelayOneWaySecondsMin
                    "commDelayOneWaySecondsMax" -> dto.commDelayOneWaySecondsMax
                    else -> error("unexpected key $key")
                }
                if (expected == null) {
                    assertNull("${dto.bodyId}.$key 应为 null", actual)
                } else {
                    assertEquals("${dto.bodyId}.$key 数值不一致", expected, actual!!, 1e-9)
                }
            }
        }
        assertTrue("应有部分天体具备环境数值", dtos.any { it.surfaceGravityMps2 != null })
        assertTrue("应有部分天体具备通信时延", dtos.any { it.commDelayOneWaySecondsMin != null })
    }

    @Test
    fun hd189733bCatalogEntryMatchesGlassRainUpgrade() {
        val merged = parseMerged()
        val hd = merged.bodies.first { it.bodyId == "exo_hd_189733b" }
        assertEquals("玻璃雨", hd.condition)
        assertEquals("exo_hd_189733b", hd.climateSpec?.bodyId)
        assertTrue(hd.forecast.all { it.condition == "玻璃雨" && it.glyph == "RAIN" })
        assertTrue(hd.forecast15.all { it.condition == "玻璃雨" && it.glyph == "RAIN" })
        assertTrue(hd.hourly.all { it.glyph == "RAIN" })
        assertTrue(hd.forecast15.all { it.windText?.contains("超音速风") == true })
    }

    @Test
    fun specialSpecAndEventRateFieldsParse() {
        val special = parseSpecial()
        val withSpec = special.bodies.filter { it.specialSpec != null }
        assertEquals(56, withSpec.size)

        val eventRates = special.bodies.mapNotNull { body -> body.specialSpec?.eventRate?.let { body.bodyId to it } }
        assertEquals(16, eventRates.size)

        val calibrated = eventRates.filter { it.second.calibrated }.map { it.first }
        assertEquals(listOf("bh_sgr_a"), calibrated)
        val sgr = special.bodies.first { it.bodyId == "bh_sgr_a" }.specialSpec!!.eventRate!!
        assertEquals("POISSON", sgr.mode)
        assertEquals(1.0, sgr.ratePerDayMin!!, 0.0)
        assertEquals(2.0, sgr.ratePerDayMax!!, 0.0)
        assertEquals("https://arxiv.org/abs/2307.11821", sgr.referenceUrl)
        assertTrue(sgr.calibrated)

        val watch = eventRates.filter { it.second.mode == "WATCH" }
        assertEquals(15, watch.size)
        watch.forEach { (bodyId, rate) ->
            assertFalse("$bodyId WATCH 不应标记校准", rate.calibrated)
            assertNull("$bodyId WATCH 不应有速率下限", rate.ratePerDayMin)
            assertNull("$bodyId WATCH 不应有速率上限", rate.ratePerDayMax)
        }
        val withoutRate = special.bodies.filter { it.bodyId != "bh_sgr_a" && it.bodyId !in watch.map { w -> w.first } }
        assertEquals(40, withoutRate.size)
        withoutRate.forEach { body ->
            assertNull("${body.bodyId} 不应有 eventRate", body.specialSpec?.eventRate)
        }
    }

    @Test
    fun solarRegionsReachTheClimateEngineWithoutChangingOtherPlanetIdentifiers() {
        val regions = mapOf(
            "sun_photosphere_corona_1p5" to "日冕 宁静",
            "sun_corona_active_example" to "活动区 日冕",
            "sun_umbra_example" to "黑子 本影",
        )
        val catalog = parseMerged().bodies.associateBy { it.bodyId }
        regions.forEach { (id, condition) ->
            val spec = requireNotNull(catalog.getValue(id).toDomain().climateSpec)
            assertEquals(condition, com.xinghou.core.domain.climate.ClimateEngine.compute(spec, 0L).condition)
        }
        catalog.values.filter { it.climateSpec?.model != "SUN" }.forEach {
            assertEquals(it.climateSpec?.bodyId, it.toDomain().climateSpec?.bodyId)
        }
    }

    @Test
    fun dtoMapsToDomainModelsWithoutLoss() {
        val merged = parseMerged()
        val mapped = merged.bodies.map { it.toDomain() }
        assertEquals(154, mapped.size)
        assertEquals(merged.bodies.map { it.bodyId }, mapped.map { it.id })

        merged.bodies.zip(mapped).forEach { (dto, model) ->
            assertEquals(dto.nameZh, model.nameZh)
            assertEquals(dto.nameEn, model.nameEn)
            assertEquals(dto.condition, model.condition)
            assertEquals(dto.temperatureC, model.temperatureC)
            assertEquals(dto.highC, model.highC)
            assertEquals(dto.lowC, model.lowC)
            assertEquals(dto.environmentPill.text, model.environmentPill.text)
            assertEquals(PillKind.valueOf(dto.environmentPill.kind), model.environmentPill.kind)
            assertEquals(parseHexColor(dto.scene.topColor), model.scene.topColor)
            assertEquals(parseHexColor(dto.scene.accentMidColor), model.scene.accentMidColor)
            assertEquals(0xFF000000L, model.scene.topColor and 0xFF000000L)
            assertEquals(dto.forecast.size, model.forecast.size)
            assertEquals(dto.forecast15.size, model.forecast15.size)
            assertEquals(dto.hourly.size, model.hourly.size)
            assertEquals(dto.details.size, model.details.size)
            assertEquals(dto.advice.size, model.advice.size)
            assertEquals(dto.climateSpec != null, model.climateSpec != null)
            assertEquals(dto.specialSpec != null, model.specialSpec != null)
            assertEquals(dto.surfaceGravityMps2, model.surfaceGravityMps2)
            assertEquals(dto.solarDayHours, model.solarDayHours)
            assertEquals(dto.siderealRotationHours, model.siderealRotationHours)
            assertEquals(dto.distanceLy, model.distanceLy)
            assertEquals(dto.commDelayOneWaySecondsMin, model.commDelayOneWaySecondsMin)
            assertEquals(dto.commDelayOneWaySecondsMax, model.commDelayOneWaySecondsMax)
        }

        val sgr = mapped.first { it.id == "bh_sgr_a" }
        assertNotNull(sgr.specialSpec)
        assertNotNull(sgr.specialSpec!!.eventRate)
        assertTrue(sgr.specialSpec!!.eventRate!!.calibrated)
        assertEquals("POISSON", sgr.specialSpec!!.eventRate!!.mode)
        assertEquals(1.0, sgr.specialSpec!!.eventRate!!.ratePerDayMin!!, 0.0)
        assertEquals(2.0, sgr.specialSpec!!.eventRate!!.ratePerDayMax!!, 0.0)

        assertEquals(56, mapped.count { it.specialSpec != null })
        assertEquals(98, mapped.count { it.climateSpec != null })
        val watchModels = mapped.filter { it.specialSpec?.eventRate?.mode == "WATCH" }
        assertEquals(15, watchModels.size)
        watchModels.forEach { body ->
            assertFalse(body.specialSpec!!.eventRate!!.calibrated)
            assertNull(body.specialSpec!!.eventRate!!.ratePerDayMin)
        }
        val mars = mapped.first { it.id == "mars_029" }
        assertNotNull(mars.climateSpec)
        assertEquals("MARS", mars.climateSpec!!.model.name)
    }

    @Test
    fun parseHexColorAndMalformedJsonFailLoudly() {
        assertEquals(0xFF7FE3D2L, parseHexColor("#7FE3D2"))
        assertEquals(0xFF7FE3D2L, parseHexColor("7FE3D2"))
        assertEquals(0x807FE3D2L, parseHexColor("#807FE3D2"))
        try {
            parseHexColor("#ABC")
            fail("非法色值应抛出异常")
        } catch (_: IllegalStateException) {
        }
        try {
            parseCatalogJson(json, "{ not-json")
            fail("畸形 JSON 应抛出异常")
        } catch (_: Exception) {
        }
    }
}
