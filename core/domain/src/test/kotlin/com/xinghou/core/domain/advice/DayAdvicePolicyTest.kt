package com.xinghou.core.domain.advice

import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo
import com.xinghou.core.model.WindUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayAdvicePolicyTest {

    private val forbiddenTerms = listOf(
        "模" + "拟", "模" + "型", "预" + "估", "估" + "算", "参" + "考" + "层",
        "规" + "则", "机" + "制", "系" + "统", "A" + "I", "N" + "PC", "气" + "闸",
        "装" + "备", "科" + "考", "快" + "照", "情" + "景", "非" + "实" + "时",
        "星候" + "预警",
    )

    private fun day(
        label: String,
        condition: String,
        lowC: Int,
        highC: Int,
        nightCondition: String = condition,
        lowK: Double? = null,
        highK: Double? = null,
        wind: WindInfo? = null,
        glyph: WeatherGlyphKind = WeatherGlyphKind.CLOUD,
    ) = ForecastDay(
        label = label, dateText = "12/26", condition = condition, glyph = glyph,
        lowC = lowC, highC = highC, nightCondition = nightCondition, nightGlyph = glyph,
        lowK = lowK, highK = highK, wind = wind,
    )

    private fun advice(icon: AdviceIcon, label: String = "主题") = LifeAdvice(label = label, icon = icon)

    @Test
    fun labelsMapWeatherBucketAndFamilyWithoutTipSentences() {
        val rain = dailyAdviceFor(day("今天", "小雨", 12, 19), advice(AdviceIcon.WIND, "防雨"))
        assertEquals("防雨", rain.label)
        assertEquals(AdviceIcon.WIND, rain.icon)

        val snow = dailyAdviceFor(day("明天", "小雪", -9, -4), advice(AdviceIcon.WIND, "防雨"))
        assertEquals("防雪", snow.label)

        val storm = dailyAdviceFor(day("今天", "雷阵雨", 15, 22), advice(AdviceIcon.SHIELD, "防雷"))
        assertEquals("防雷", storm.label)

        val hotPulse = dailyAdviceFor(day("今天", "晴", 26, 35), advice(AdviceIcon.PULSE, "运动"))
        assertEquals("早晚", hotPulse.label)

        val coldPulse = dailyAdviceFor(day("今天", "晴", -12, -3), advice(AdviceIcon.PULSE, "运动"))
        assertEquals("热身", coldPulse.label)

        val hotOutfit = dailyAdviceFor(day("今天", "晴", 26, 35), advice(AdviceIcon.SUIT, "穿搭"))
        assertEquals("轻装", hotOutfit.label)

        val spreadOutfit = dailyAdviceFor(
            day("今天", "多云", 8, 28, wind = null),
            advice(AdviceIcon.SUIT, "穿搭"),
        )
        assertEquals("分层", spreadOutfit.label)
    }

    @Test
    fun labelsAreShortCleanAndNeverContainSloganSentences() {
        val conds = listOf("晴", "晴间多云", "多云", "阴", "小雨", "中雨", "雷阵雨", "小雪", "暴雪", "雨夹雪", "沙尘暴", "雾", "强风", "极寒 稀薄大气", "监测中")
        val temps = listOf(-20 to -8, 12 to 19, 20 to 35, 16 to 22)
        for (cond in conds) {
            for ((low, high) in temps) {
                val d = day("今天", cond, low, high, wind = WindInfo(3.0, WindUnit.MPS))
                for (icon in AdviceIcon.entries) {
                    for (special in listOf(false, true)) {
                        val r = dailyAdviceFor(d, advice(icon, "装备与科考"), special)
                        assertTrue("label 超长或为空: ${r.label}", r.label.length in 1..4)
                        assertEquals(icon, r.icon)
                        for (term in forbiddenTerms) {
                            assertFalse("label 含禁词 $term: ${r.label}", r.label.contains(term))
                        }
                        assertFalse(r.label.contains('\u00B7'))
                        assertFalse("不得返回口号短句: ${r.label}", r.label.contains("再") || r.label.contains("勤"))
                    }
                }
            }
        }
    }

    @Test
    fun extremeKelvinDaysKeepCleanLabels() {
        val d = day("今天", "耀发活跃", 0, 0, lowK = 9.8e5, highK = 1.0e6, glyph = WeatherGlyphKind.FLARE)
        for (icon in AdviceIcon.entries) {
            val r = dailyAdviceFor(d, advice(icon, "主题"), special = true)
            assertTrue(r.label.length in 1..4)
            assertFalse(r.label.contains("温" + "和"))
            assertFalse(r.label.contains("冰" + "点"))
        }
    }

    @Test
    fun identicalDaysProduceIdenticalContentAndSelectedIconIsPreserved() {
        val identical = day("今天", "晴", -73, -19, wind = WindInfo(8.7, WindUnit.MPS))
        for (icon in AdviceIcon.entries) {
            val selected = LifeAdvice(label = "夜间保暖", icon = icon, reason = "外层说明", detail = "详情")
            val first = dailyAdviceFor(identical, selected)
            val second = dailyAdviceFor(identical, selected)
            assertEquals(first, second)
            assertEquals(icon, first.icon)
            assertTrue(first.label.isNotBlank())
        }
    }
}
