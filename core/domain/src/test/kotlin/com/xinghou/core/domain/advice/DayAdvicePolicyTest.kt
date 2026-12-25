package com.xinghou.core.domain.advice

import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo
import com.xinghou.core.model.WindUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

    private fun rainSelected(icon: AdviceIcon = AdviceIcon.WIND) =
        LifeAdvice(label = "防雨", icon = icon, reason = "外层说明不应直接充当三日正文", detail = "详情")

    private fun emWidth(s: String): Double = s.sumOf { ch ->
        when {
            ch.code >= 0x2E80 || ch == '，' || ch == '。' || ch == '；' -> 1.0
            ch == ' ' -> 0.35
            else -> 0.58
        }
    }

    @Test
    fun threeDistinctDaysWithRainThemeProduceDifferentSummariesWithDayFacts() {
        val days = listOf(
            day("今天", "晴", 18, 26, glyph = WeatherGlyphKind.SUN),
            day("明天", "小雨", 12, 19, glyph = WeatherGlyphKind.RAIN),
            day("后天", "小雪", -9, -4, glyph = WeatherGlyphKind.SNOW),
        )
        val results = days.map { dailyAdviceFor(it, rainSelected(), TemperatureUnit.CELSIUS, special = false) }
        assertEquals(3, results.map { it.summary }.distinct().size)
        results.forEachIndexed { i, r ->
            val d = days[i]
            assertTrue("label 需 1..4 字: ${r.label}", r.label.isNotBlank() && r.label.length <= 4)
            assertTrue("summary 含当日条件 ${d.condition}: ${r.summary}", r.summary.contains(d.condition))
            assertTrue(
                "summary 含格式化高温 ${TemperatureFormatter.formatDayHigh(d, TemperatureUnit.CELSIUS)}: ${r.summary}",
                r.summary.contains(TemperatureFormatter.formatDayHigh(d, TemperatureUnit.CELSIUS)),
            )
            assertTrue("summary 紧凑不超长: ${r.summary} (${r.summary.length})", r.summary.length <= 18)
            assertTrue("summary 视觉宽度适配 3 行: ${emWidth(r.summary)}", emWidth(r.summary) <= 15.6)
            assertEquals(rainSelected().icon, r.icon)
        }
    }

    @Test
    fun fahrenheitModeIncludesFahrenheitAndNeverBareCelsiusValues() {
        val days = listOf(
            day("今天", "晴", 18, 26),
            day("明天", "中雨", 10, 16),
            day("后天", "大雪", -12, -5),
        )
        for (icon in listOf(AdviceIcon.WIND, AdviceIcon.SUIT, AdviceIcon.SUN, AdviceIcon.WATER, AdviceIcon.OBSERVE)) {
            val selected = LifeAdvice(label = "建议", icon = icon)
            days.forEach { d ->
                val r = dailyAdviceFor(d, selected, TemperatureUnit.FAHRENHEIT, special = false)
                assertTrue("°F 模式须含 °F: ${r.summary}", r.summary.contains("°F"))
                assertTrue("含当日 formatDayHigh: ${r.summary}", r.summary.contains(TemperatureFormatter.formatDayHigh(d, TemperatureUnit.FAHRENHEIT)))
                val cHigh = TemperatureFormatter.formatDayHigh(d, TemperatureUnit.CELSIUS)
                assertFalse("不得残留未转换摄氏串 $cHigh: ${r.summary}", r.summary.contains(cHigh))
                assertFalse("不得残留未转换摄氏高温数值 ${d.highC}°: ${r.summary}", r.summary.contains("${d.highC}°"))
            }
        }
    }

    @Test
    fun extremeKelvinDaysUseFormattedKelvinExtremesAndNeverMildOrFreezingWords() {
        val d = day("今天", "耀发活跃", 0, 0, lowK = 9.8e5, highK = 1.0e6, glyph = WeatherGlyphKind.FLARE)
        for (icon in AdviceIcon.entries) {
            val selected = LifeAdvice(label = "主题", icon = icon)
            for (unit in TemperatureUnit.entries) {
                val r = dailyAdviceFor(d, selected, unit, special = true)
                assertTrue(r.summary.contains(TemperatureFormatter.formatDayHigh(d, unit)))
                assertFalse("极温天不得称温和: ${r.summary}", r.summary.contains("温" + "和"))
                assertFalse("极温天不得称冰点: ${r.summary}", r.summary.contains("冰" + "点"))
                assertTrue(r.label.length in 1..4)
                assertTrue(r.summary.length <= 18)
                assertTrue(emWidth(r.summary) <= 15.6)
                if (unit == TemperatureUnit.KELVIN) assertTrue(r.summary.contains("K"))
                if (unit == TemperatureUnit.FAHRENHEIT) assertTrue(r.summary.contains("°F"))
            }
        }
    }

    @Test
    fun everyAdviceIconFamilyProducesCompactCleanTextWithoutEquipmentOrScienceWords() {
        val days = listOf(
            day("今天", "晴", 18, 26),
            day("明天", "雷阵雨", 15, 22),
            day("后天", "暴雪", -15, -6),
            day("周四", "沙尘暴", 8, 17),
            day("周五", "强风", 4, 12, wind = WindInfo(12.0, WindUnit.MPS)),
        )
        for (icon in AdviceIcon.entries) {
            val selected = LifeAdvice(label = "装备与科考", icon = icon)
            days.forEach { d ->
                for (unit in TemperatureUnit.entries) {
                    for (special in listOf(false, true)) {
                        val r = dailyAdviceFor(d, selected, unit, special)
                        assertTrue("label 超长或为空: ${r.label}", r.label.length in 1..4)
                        assertTrue("summary 超长: ${r.summary} (${r.summary.length})", r.summary.length <= 18)
                        assertTrue("summary 视觉宽超预算: ${emWidth(r.summary)} ${r.summary}", emWidth(r.summary) <= 15.6)
                        for (term in forbiddenTerms) {
                            assertFalse("label 含禁词 $term: ${r.label}", r.label.contains(term))
                            assertFalse("summary 含禁词 $term: ${r.summary}", r.summary.contains(term))
                        }
                        assertFalse(r.label.contains('\u00B7'))
                        assertFalse(r.summary.contains('\u00B7'))
                        assertNotEquals(selected.reason, r.summary)
                    }
                }
            }
        }
    }

    @Test
    fun identicalThreeDayForecastStillProducesDistinctDeterministicSummaries() {
        val identical = day("今天", "晴", -73, -19, wind = WindInfo(8.7, WindUnit.MPS))
        for (icon in AdviceIcon.entries) {
            val selected = LifeAdvice(label = "夜间保暖", icon = icon, reason = "外层说明", detail = "详情")
            val results = (0..2).map { i ->
                dailyAdviceFor(identical, selected, TemperatureUnit.CELSIUS, special = false, dayIndex = i)
            }
            assertEquals("icon=$icon 三日正文应互不相同: ${results.map { it.summary }}", 3, results.map { it.summary }.distinct().size)
            results.forEach { r ->
                assertTrue(r.summary.isNotBlank())
                assertTrue("含条件: ${r.summary}", r.summary.contains("晴"))
                assertTrue(
                    "含格式化高温: ${r.summary}",
                    r.summary.contains(TemperatureFormatter.formatDayHigh(identical, TemperatureUnit.CELSIUS)),
                )
                assertTrue("summary 超长: ${r.summary}", r.summary.length <= 18)
                assertTrue("summary 超宽: ${emWidth(r.summary)} ${r.summary}", emWidth(r.summary) <= 15.6)
                assertFalse(r.summary.contains('\u00B7'))
                for (term in forbiddenTerms) assertFalse("含禁词 $term: ${r.summary}", r.summary.contains(term))
            }
            val repeated = (0..2).map { i ->
                dailyAdviceFor(identical, selected, TemperatureUnit.CELSIUS, special = false, dayIndex = i)
            }
            assertEquals(results, repeated)
            assertEquals(results[0], dailyAdviceFor(identical, selected, TemperatureUnit.CELSIUS, special = false))
        }
    }

    @Test
    fun windSpreadAndNightConditionAlsoDifferentiateSummary() {
        val base = day("今天", "多云", 16, 22, nightCondition = "多云")
        val calm = dailyAdviceFor(base, rainSelected(), TemperatureUnit.CELSIUS, special = false)
        val windy = dailyAdviceFor(base.copy(wind = WindInfo(11.0, WindUnit.MPS)), rainSelected(), TemperatureUnit.CELSIUS, special = false)
        val spread = dailyAdviceFor(base.copy(lowC = 8, highC = 28, wind = null), rainSelected(), TemperatureUnit.CELSIUS, special = false)
        val nightWet = dailyAdviceFor(base.copy(nightCondition = "小雨", wind = null), rainSelected(), TemperatureUnit.CELSIUS, special = false)
        val all = listOf(calm.summary, windy.summary, spread.summary, nightWet.summary)
        assertEquals("风况、K 温差与夜间条件应使建议正文互不相同: $all", 4, all.distinct().size)

        val outfit = LifeAdvice(label = "穿搭", icon = AdviceIcon.SUIT)
        val o = listOf(
            dailyAdviceFor(base, outfit, TemperatureUnit.CELSIUS, false).summary,
            dailyAdviceFor(base.copy(wind = WindInfo(11.0, WindUnit.MPS)), outfit, TemperatureUnit.CELSIUS, false).summary,
            dailyAdviceFor(base.copy(lowC = 8, highC = 28), outfit, TemperatureUnit.CELSIUS, false).summary,
            dailyAdviceFor(base.copy(nightCondition = "小雨"), outfit, TemperatureUnit.CELSIUS, false).summary,
        )
        assertEquals(o.toString(), 4, o.distinct().size)
    }

    @Test
    fun largeMatrixSweepKeepsLabelAndSummaryWithinBudgetAndClean() {
        val conds = listOf("晴", "晴间多云", "多云", "阴", "小雨", "中雨", "雷阵雨", "小雪", "暴雪", "雨夹雪", "沙尘暴", "雾", "强风", "极寒 稀薄大气", "监测中")
        val temps = listOf(
            Triple(-20, -8, null as Double?),
            Triple(12, 19, null),
            Triple(20, 35, null),
            Triple(16, 22, null),
        )
        for (cond in conds) {
            for ((low, high, _) in temps) {
                val d = day("今天", cond, low, high, wind = WindInfo(3.0, WindUnit.MPS))
                for (icon in AdviceIcon.entries) {
                    for (unit in TemperatureUnit.entries) {
                        val r = dailyAdviceFor(d, LifeAdvice("测试主题标签较长", icon = icon), unit, false)
                        assertTrue("label: ${r.label}", r.label.length in 1..4)
                        assertTrue("summary 超 18 字符: ${r.summary} (${r.summary.length})", r.summary.length <= 18)
                        assertTrue("summary 超宽: ${emWidth(r.summary)} ${r.summary}", emWidth(r.summary) <= 15.6)
                        assertTrue("summary 含温度: ${r.summary}", r.summary.contains(TemperatureFormatter.formatDayHigh(d, unit)))
                        for (term in forbiddenTerms) assertFalse(r.summary.contains(term))
                    }
                }
            }
        }
    }
}
