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

class DestinationLabelsTest {

    private fun body(
        id: String,
        nameZh: String,
        shortNameZh: String = "",
        parentNameZh: String = "",
        subtitleZh: String = "",
        locationName: String = nameZh,
        nameEn: String = id,
    ): CelestialBody = CelestialBody(
        id = id,
        parentNameZh = parentNameZh,
        nameZh = nameZh,
        nameEn = nameEn,
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = locationName,
        condition = "晴",
        temperatureC = 20,
        highC = 25,
        lowC = 15,
        environmentPill = EnvironmentPill("风速 1.0 m/s", PillKind.WIND),
        scene = SceneSpec(SceneKind.EARTH_NIGHT_CLOUD, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        shortNameZh = shortNameZh,
        subtitleZh = subtitleZh,
    )

    @Test
    fun fiveSpecialDestinationsMatchApprovedNames() {
        val cases = listOf(
            body(
                id = "sun_umbra_example",
                nameZh = "太阳黑子 本影",
                parentNameZh = "太阳",
            ) to ("黑子本影" to "太阳"),
            body(
                id = "sun_core_center",
                nameZh = "太阳核心",
                parentNameZh = "太阳",
            ) to ("太阳核心" to "太阳"),
            body(
                id = "bh_cyg_x1",
                nameZh = "X-1",
                shortNameZh = "天鹅座 X-1",
                parentNameZh = "天鹅座",
                subtitleZh = "天鹅座",
                locationName = "X-1",
            ) to ("X-1" to "天鹅座"),
            body(
                id = "nova_t_coronae_borealis",
                nameZh = "T Coronae Borealis",
                shortNameZh = "北冕座T",
                parentNameZh = "北冕座",
                subtitleZh = "T Coronae Borealis",
                locationName = "T Coronae Borealis",
            ) to ("T CrB" to "北冕座"),
            body(
                id = "milky_way",
                nameZh = "银河系银核观测面",
                shortNameZh = "",
                parentNameZh = "银河系",
                locationName = "银河系银核观测面",
            ) to ("银核观测面" to "银河系"),
        )
        for ((input, expected) in cases) {
            assertEquals("title ${input.id}", expected.first, destinationTitleFor(input))
            assertEquals("location ${input.id}", expected.second, destinationLocationFor(input))
            assertEquals(expected, destinationCardLabelFor(input))
        }
    }

    @Test
    fun parentPrefixIsStrippedOnlyWhenRemainderIsReadable() {
        val marsCrater = body(
            id = "mars_029",
            nameZh = "火星 耶泽罗撞击坑",
            shortNameZh = "耶泽罗撞击坑",
            parentNameZh = "火星",
            subtitleZh = "耶泽罗撞击坑",
            locationName = "火星 耶泽罗撞击坑",
        )
        assertEquals("耶泽罗撞击坑", destinationTitleFor(marsCrater))
        assertEquals("火星", destinationLocationFor(marsCrater))

        val marsMountain = body(
            id = "mars_027",
            nameZh = "火星 奥林帕斯山",
            shortNameZh = "",
            parentNameZh = "火星",
            locationName = "火星 奥林帕斯山",
        )
        assertEquals("奥林帕斯山", destinationTitleFor(marsMountain))
        assertEquals("火星", destinationLocationFor(marsMountain))

        val oneCharRemainder = body(
            id = "sun_core_center",
            nameZh = "太阳核心",
            parentNameZh = "太阳",
        )
        assertEquals("太阳核心", destinationTitleFor(oneCharRemainder))
    }

    @Test
    fun coordinateParentheticalIsRemovedAndSpaceNamesKeepMeaningfulSpaces() {
        val neptuneBand = body(
            id = "neptune_058",
            nameZh = "南极区（约 80°S）",
            parentNameZh = "海王星",
            locationName = "南极区（约 80°S）",
        )
        assertEquals("南极区", destinationTitleFor(neptuneBand))
        assertEquals("海王星", destinationLocationFor(neptuneBand))

        val blackHole = body(
            id = "bh_ss433",
            nameZh = "SS 433",
            shortNameZh = "SS 433",
            parentNameZh = "天鹰座",
            subtitleZh = "天鹰座",
            locationName = "SS 433",
        )
        assertEquals("SS 433", destinationTitleFor(blackHole))
        assertEquals("天鹰座", destinationLocationFor(blackHole))
    }

    @Test
    fun duplicateBandNamesKeepOwnParentLocation() {
        val jupiter = body(id = "jupiter_044", nameZh = "赤道带", parentNameZh = "木星", locationName = "赤道带")
        val saturn = body(id = "saturn_048", nameZh = "赤道带", parentNameZh = "土星", locationName = "赤道带")
        assertEquals("赤道带", destinationTitleFor(jupiter))
        assertEquals("赤道带", destinationTitleFor(saturn))
        assertEquals("木星", destinationLocationFor(jupiter))
        assertEquals("土星", destinationLocationFor(saturn))
        assertEquals("赤道带" to "木星", destinationCardLabelFor(jupiter))
        assertEquals("赤道带" to "土星", destinationCardLabelFor(saturn))
    }

    @Test
    fun locationFallsBackToShortLocationSegmentThenName() {
        val noParent = body(
            id = "earth_in_salah",
            nameZh = "撒哈拉腹地 因萨拉赫",
            shortNameZh = "因萨拉赫",
            parentNameZh = "",
            subtitleZh = "撒哈拉腹地",
            locationName = "撒哈拉腹地 因萨拉赫",
        )
        assertEquals("因萨拉赫", destinationTitleFor(noParent))
        assertEquals("撒哈拉腹地", destinationLocationFor(noParent))

        val blankLocation = body(
            id = "earth_everest",
            nameZh = "珠穆朗玛峰",
            parentNameZh = "",
            locationName = "   ",
        )
        assertEquals("珠穆朗玛峰", destinationLocationFor(blankLocation))
    }
}
