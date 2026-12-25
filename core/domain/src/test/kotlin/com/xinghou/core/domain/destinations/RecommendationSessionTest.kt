package com.xinghou.core.domain.destinations

import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationSessionTest {

    private fun body(
        id: String,
        parentBodyId: String,
        special: Boolean = false,
    ): CelestialBody = CelestialBody(
        id = id,
        parentBodyId = parentBodyId,
        parentNameZh = parentBodyId,
        nameZh = "测试 $id",
        nameEn = id,
        bodyType = BodyType.PLANET,
        landable = !special,
        primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = "测试 $id",
        condition = "晴",
        temperatureC = 20,
        highC = 24,
        lowC = 16,
        environmentPill = EnvironmentPill("", PillKind.WIND),
        scene = SceneSpec(SceneKind.EARTH_NIGHT_CLOUD, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        extremeTemperatureK = if (special) 1.0e5 else null,
        forecastKind = if (special) "DETERMINISTIC" else "NORMAL",
        category = if (special) "BLACK_HOLE" else "",
    )

    private val groups = listOf(
        "earth", "mars", "moon", "mercury", "venus", "pluto",
        "sun", "jupiter", "saturn", "uranus", "neptune",
    )

    private fun catalog(): List<CelestialBody> {
        val base = buildList {
            add(body("mars_029", "mars"))
            add(body("earth_everest", "earth"))
            add(body("moon_017", "moon"))
            add(body("jupiter_044", "jupiter"))
            groups.forEach { group ->
                repeat(4) { index ->
                    val id = if (group == "mars" && index == 0) "mars_029" else if (group == "earth" && index == 0) "earth_everest" else if (group == "moon" && index == 0) "moon_017" else if (group == "jupiter" && index == 0) "jupiter_044" else "${group}_item$index"
                    if (none { it.id == id }) add(body(id, group))
                }
            }
            repeat(4) { index -> add(body("exo_item$index", "exo_rocky")) }
        }
        val specials = (0 until 30).map { body("special_$it", "special_parent_$it", special = true) }
        return base + specials
    }

    @Test
    fun groupingSplitsTwelveMainGroupsAndSpecial() {
        val bodies = catalog()
        val grouped = bodies.groupBy { recommendationGroupOf(it) }
        assertEquals(12, grouped.keys.count { it != "special" })
        assertEquals(30, grouped["special"]?.size)
        assertTrue(grouped.keys.containsAll(groups + "exo"))
        assertEquals("special", recommendationGroupOf(body("special_x", "any", special = true)))
    }

    @Test
    fun sameSeedIsStableAndResultsAreDistinctUnaddedWithExpectedComposition() {
        val bodies = catalog()
        val session = RecommendationSession(7L)
        val first = session.featuredIds(bodies, emptySet())
        val second = session.featuredIds(bodies, emptySet())
        val third = session.featuredIds(bodies, emptySet())
        assertEquals(first, second)
        assertEquals(first, third)
        assertEquals(16, first.size)
        assertEquals(16, first.distinct().size)
        val byId = bodies.associateBy { it.id }
        val resultGroups = first.map { recommendationGroupOf(byId.getValue(it)) }
        assertTrue("12 个主组全部出现", groups.all { it in resultGroups } && "exo" in resultGroups)
        assertEquals(3, resultGroups.count { it == "special" })
    }

    @Test
    fun differentSeedsChangeOrderOrComposition() {
        val bodies = catalog()
        val results = (1L..5L).map { RecommendationSession(it).featuredIds(bodies, emptySet()) }
        assertNotEquals(results[0], results[1])
        assertTrue("不同 seed 结果应有差异", results.toSet().size >= 4)
    }

    @Test
    fun savedItemsAreExcludedAndRetainedItemsKeepRelativeOrder() {
        val bodies = catalog()
        val session = RecommendationSession(11L)
        val first = session.featuredIds(bodies, emptySet())
        val saved = first.take(5).toSet()
        val second = session.featuredIds(bodies, saved)
        assertEquals(16, second.size)
        assertTrue(second.none { it in saved })
        val retained = first.filter { it !in saved }
        val secondRetained = second.filter { it in retained }
        assertEquals(retained, secondRetained)
    }

    @Test
    fun defaultFourAreNotForcedIntoRecommendations() {
        val bodies = catalog()
        val defaults = SavedDestinations.DefaultIds.toSet()
        val someSeedOmitsAtLeastOne = (1L..20L).any { seed ->
            val result = RecommendationSession(seed).featuredIds(bodies, emptySet())
            !result.containsAll(defaults)
        }
        assertTrue("不应强制默认 4 项全部占席", someSeedOmitsAtLeastOne)
    }

    @Test
    fun smallPoolStillReturnsAllAvailableWithoutDuplicates() {
        val small = listOf(body("a", "earth"), body("b", "mars"), body("c", "moon"))
        val result = RecommendationSession(3L).featuredIds(small, emptySet(), count = 16)
        assertEquals(setOf("a", "b", "c"), result.toSet())
        assertEquals(3, result.size)
        val allSaved = RecommendationSession(3L).featuredIds(small, setOf("a", "b"), count = 16)
        assertEquals(3, allSaved.size)
        assertTrue(allSaved.containsAll(listOf("a", "b", "c")))
    }
}
