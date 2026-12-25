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

class DestinationSearchTest {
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

    private fun ids(q: String, scope: SearchScope = SearchScope.ALL, saved: Set<String> = emptySet(), featured: Set<String> = emptySet()) =
        DestinationSearch.search(bodies, q, scope, saved, featured).map { it.body.id }

    @Test
    fun chineseParentKeywordsReturnAllChildren() {
        assertEquals(setOf("mars_029", "mars_027"), ids("火星").toSet())
        assertEquals(setOf("saturn_049", "titan"), ids("土星").toSet())
    }

    @Test
    fun englishParentAndCaseInsensitiveWork() {
        assertEquals(setOf("mars_029", "mars_027"), ids("MARS").toSet())
        assertEquals(setOf("earth_everest"), ids("everest").toSet())
        assertEquals(setOf("saturn_049"), ids("North Polar Hexagon").toSet())
    }

    @Test
    fun aliasesSynonymsAndInternalSpacesWork() {
        assertEquals(setOf("earth_everest"), ids("珠峰").toSet())
        assertEquals(setOf("earth_everest"), ids("珠 峰").toSet())
        assertEquals(setOf("saturn_049"), ids("北极六边形风暴").toSet())
        assertEquals(setOf("saturn_049"), ids("土星北极六边形").toSet())
        assertEquals(setOf("bh_sgr_a"), ids("黑洞").toSet())
        assertEquals(setOf("bh_sgr_a"), ids("Sgr A*").toSet())
    }

    @Test
    fun supernovaAndGalaxyTagsMatchOnlySpecialObjects() {
        assertEquals(setOf("sn1987a", "crab_nebula"), ids("超新星").toSet())
        assertEquals(setOf("bh_sgr_a"), ids("银河系").toSet())
        assertEquals(setOf("crab_nebula"), ids("蟹状星云").toSet())
    }

    @Test
    fun dynamicConditionIsNotSearchable() {
        assertTrue(ids("晴").isEmpty())
    }

    @Test
    fun scopesAndSingleCharGuard() {
        assertEquals(emptyList<String>(), ids("火星", SearchScope.FEATURED, featured = setOf("earth_everest")))
        assertEquals(setOf("earth_everest"), ids("珠穆朗玛", SearchScope.FEATURED, featured = setOf("earth_everest")).toSet())
        assertTrue(ids("星").size <= 2)
    }
}
