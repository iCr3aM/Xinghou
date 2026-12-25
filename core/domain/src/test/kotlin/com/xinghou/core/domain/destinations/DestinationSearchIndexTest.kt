package com.xinghou.core.domain.destinations

import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationSearchIndexTest {

    private fun body(
        id: String,
        parentZh: String,
        parentEn: String,
        nameZh: String,
        nameEn: String,
        aliases: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        condition: String = "晴",
    ) = CelestialBody(
        id = id,
        parentBodyId = parentZh,
        parentNameZh = parentZh,
        parentNameEn = parentEn,
        nameZh = nameZh,
        nameEn = nameEn,
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = nameZh,
        condition = condition,
        temperatureC = 0,
        highC = 0,
        lowC = 0,
        environmentPill = EnvironmentPill("", PillKind.RADIATION),
        scene = SceneSpec(SceneKind.MARS_TWILIGHT, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        forecast15 = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        aliases = aliases,
        tags = tags,
    )

    private val bodies = listOf(
        body("mars_029", "火星", "Mars", "耶泽罗撞击坑", "Jezero Crater"),
        body("mars_027", "火星", "Mars", "奥林匹斯山", "Olympus Mons"),
        body("earth_everest", "地球", "Earth", "珠穆朗玛峰", "Mount Everest"),
        body("earth_mariana", "地球", "Earth", "马里亚纳海沟", "Mariana Trench", aliases = listOf("挑战者深渊", "Challenger Deep")),
        body("saturn_049", "土星", "Saturn", "北极六边形", "North Polar Hexagon", aliases = listOf("北极六边形风暴", "土星北极六边形"), tags = listOf("极区")),
        body("bh_sgr_a", "人马座", "Sagittarius", "A*", "Sagittarius A*", aliases = listOf("人马座A*", "Sgr A*"), tags = listOf("黑洞", "银河系")),
        body("sn1987a", "大麦哲伦云", "Large Magellanic Cloud", "SN 1987A", "SN 1987A", tags = listOf("超新星", "遗迹")),
        body("crab_nebula", "金牛座", "Taurus", "蟹状星云", "Crab Nebula", tags = listOf("超新星", "遗迹")),
        body("titan", "土星", "Saturn", "土卫六", "Titan", aliases = listOf("Titan"), tags = listOf("甲烷", "着陆")),
        body("exo_hd", "飞马座", "Pegasus", "WASP-76b", "WASP-76b", tags = listOf("铁雨", "系外行星")),
    )

    @Test
    fun indexMatchesReferenceSearchForTypicalQueries() {
        val index = DestinationSearchIndex.build(bodies)
        val queries = listOf(
            "火星", "MARS", "everest", "珠峰", "珠 峰", "北极六边形风暴", "土星北极六边形",
            "黑洞", "Sgr A*", "超新星", "银河系", "蟹状星云", "晴", "星", "火星 耶泽罗", "WASP",
        )
        val scopes = listOf(SearchScope.ALL, SearchScope.FEATURED)
        val saved = setOf("earth_everest")
        val featured = setOf("earth_everest", "mars_029", "titan")
        for (query in queries) {
            for (scope in scopes) {
                val expected = DestinationSearch.search(bodies, query, scope, saved, featured)
                val actual = index.search(query, scope, saved, featured)
                assertEquals("query=$query scope=$scope", expected.map { it.body.id }, actual.map { it.body.id })
                assertEquals("scores query=$query scope=$scope", expected.map { it.score }, actual.map { it.score })
            }
        }
        assertEquals(DestinationSearch.normalize("珠 峰！"), "珠峰")
    }

    @Test
    fun thousandQueriesOn128BodiesStayUnderBudget() {
        val big = (0 until 128).map { i ->
            body(
                id = "body_$i",
                parentZh = if (i % 2 == 0) "火星" else "土星",
                parentEn = if (i % 2 == 0) "Mars" else "Saturn",
                nameZh = "测试地点$i",
                nameEn = "Test Place $i",
                aliases = listOf("别名$i", "alias$i"),
                tags = listOf("标签$i", "tag$i"),
            )
        }
        val index = DestinationSearchIndex.build(big)
        val queries = (0 until 1000).map { i ->
            when (i % 4) {
                0 -> "测试地点${i % 128}"
                1 -> "alias${i % 128}"
                2 -> "不存在的关键词$i"
                else -> "火星"
            }
        }
        val start = System.nanoTime()
        var hits = 0
        for (q in queries) hits += index.search(q).size
        val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
        println("DestinationSearchIndex 1000 queries on 128 bodies: %.2f ms, hits=%d".format(elapsedMs, hits))
        assertTrue("1000 次查询应远小于 500ms，实测 $elapsedMs ms", elapsedMs < 500.0)
        assertTrue(hits > 0)
    }
}
