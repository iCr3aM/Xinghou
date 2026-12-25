package com.xinghou.core.domain.destinations

import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchPreviewPolicyTest {

    private fun body(id: String, condition: String) = CelestialBody(
        id = id,
        parentBodyId = "earth",
        parentNameZh = "地球",
        nameZh = id,
        nameEn = id,
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = id,
        condition = condition,
        temperatureC = 20,
        highC = 24,
        lowC = 16,
        environmentPill = EnvironmentPill("", PillKind.WIND),
        scene = SceneSpec(SceneKind.EARTH_NIGHT_CLOUD, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
    )

    @Test
    fun savedUsesLiveValueWhileUnaddedUsesFreshPreviewOrBase() {
        val base = body("a", "晴")
        val live = body("a", "实时")
        val fresh = PreviewEntry(minuteBucket = 100L, body = body("a", "预览"))
        val stale = PreviewEntry(minuteBucket = 99L, body = body("a", "过期"))

        assertEquals("实时", selectCardDisplayBody(base, mapOf("a" to live), emptyMap(), 100L, isSaved = true).condition)
        assertEquals("晴", selectCardDisplayBody(base, emptyMap(), emptyMap(), 100L, isSaved = true).condition)
        assertEquals("预览", selectCardDisplayBody(base, emptyMap(), mapOf("a" to fresh), 100L, isSaved = false).condition)
        assertEquals("晴", selectCardDisplayBody(base, emptyMap(), mapOf("a" to stale), 100L, isSaved = false).condition)
        assertEquals("预览", selectCardDisplayBody(base, mapOf("a" to live), mapOf("a" to fresh), 100L, isSaved = false).condition)
    }

    @Test
    fun previewTargetsFilterSavedDedupeAndLimit() {
        val list = (0 until 30).map { body("id_$it", "晴") }
        val targets = previewTargetIds(list, savedIds = setOf("id_0", "id_1"), limit = 16)
        assertEquals(16, targets.size)
        assertEquals(16, targets.distinct().size)
        assertEquals("id_2", targets.first())
        assertEquals(listOf("id_2", "id_3"), previewTargetIds(list, savedIds = setOf("id_0", "id_1"), limit = 2))
        assertEquals(emptyList<String>(), previewTargetIds(list, savedIds = emptySet(), limit = 0))
        assertEquals(listOf("id_0"), previewTargetIds(listOf(body("id_0", "晴"), body("id_0", "阴")), limit = 16))
    }
}
