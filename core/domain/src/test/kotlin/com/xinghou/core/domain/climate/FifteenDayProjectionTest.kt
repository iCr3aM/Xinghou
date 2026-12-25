package com.xinghou.core.domain.climate

import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DayActual
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherGlyphKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FifteenDayProjectionTest {
    private fun body(yesterday: DayActual?): CelestialBody = CelestialBody(
        id = "earth_x",
        parentBodyId = "earth",
        parentNameZh = "地球",
        nameZh = "测试站",
        nameEn = "Test",
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = "测试站",
        condition = "晴",
        temperatureC = 20,
        highC = 24,
        lowC = 16,
        environmentPill = EnvironmentPill("", PillKind.WIND),
        scene = SceneSpec(SceneKind.EARTH_NIGHT_CLOUD, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        forecast15 = (0 until 15).map { i ->
            ForecastDay(
                label = when (i) { 0 -> "今天"; 1 -> "明天"; else -> "周${"一二三四五六日"[(i - 2) % 7]}" },
                dateText = "12/${(26 + i).toString().padStart(2, '0')}",
                condition = if (i == 0) "晴" else "高温 云层",
                glyph = WeatherGlyphKind.SUN,
                lowC = 10,
                highC = 20,
                nightCondition = if (i == 0) "晴 低温" else "高温 云层",
                nightGlyph = WeatherGlyphKind.MOON,
                highK = 293.15 + i,
                lowK = 283.15 + i,
                probability = if (i == 0) 35 else null,
            )
        },
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        yesterday = yesterday,
    )

    @Test
    fun `without yesterday today is index zero`() {
        val (rows, today) = fifteenDayRows(body(null), TemperatureUnit.CELSIUS)
        assertEquals(15, rows.size)
        assertEquals(0, today)
        assertTrue(rows[0].isToday)
        assertEquals("低温", rows[0].nightCondition)
        assertTrue(rows[0].hasNightDifference)
        assertEquals(35, rows[0].probability)
    }

    @Test
    fun `with yesterday there are sixteen rows and today index one`() {
        val yesterday = DayActual(
            dateText = "12/24",
            condition = "多云",
            glyph = WeatherGlyphKind.CLOUD,
            nightCondition = "晴",
            nightGlyph = WeatherGlyphKind.MOON,
            lowC = 5,
            highC = 12,
            lowK = 278.15,
            highK = 285.15,
        )
        val (rows, today) = fifteenDayRows(body(yesterday), TemperatureUnit.CELSIUS)
        assertEquals(16, rows.size)
        assertEquals(1, today)
        assertTrue(rows[0].isYesterday)
        assertFalse(rows[1].isYesterday)
        assertTrue(rows[1].isToday)
        assertEquals("晴", rows[0].nightCondition)
        assertEquals("晴", rows[1].condition)
        assertEquals("高温 云层", rows[2].condition)
    }

    @Test
    fun `formats temperatures in active unit`() {
        val (rows, _) = fifteenDayRows(body(null), TemperatureUnit.KELVIN)
        assertTrue(rows[0].highText.endsWith("K"))
    }

    @Test
    fun `strip night prefix only removes duplicate leading condition`() {
        assertEquals("低温", stripNightPrefix("晴", "晴 低温"))
        assertEquals("", stripNightPrefix("晴", "晴"))
        assertEquals("雷阵雨", stripNightPrefix("多云", "雷阵雨"))
    }
}
