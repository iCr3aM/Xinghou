package com.xinghou.core.domain.env

import com.xinghou.core.model.AtmosphericMetrics
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.TemperatureUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnvironmentConverterTest {
    @Test
    fun temperatureConversions() {
        assertEquals(273.15, EnvironmentConverter.celsiusToKelvin(0.0), 1e-9)
        assertEquals(212.0, EnvironmentConverter.celsiusToFahrenheit(100.0), 1e-9)
        assertEquals(0.0, EnvironmentConverter.fahrenheitToCelsius(32.0), 1e-9)
        assertEquals("212°F", EnvironmentConverter.formatConvertedTemperatureC(100.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("0°", EnvironmentConverter.formatConvertedTemperatureC(0.0, TemperatureUnit.CELSIUS))
    }

    @Test
    fun pressureConversions() {
        assertEquals(1.0, EnvironmentConverter.hpaToAtm(1013.25), 1e-9)
        assertEquals(101.325, EnvironmentConverter.hpaToKpa(1013.25), 1e-9)
        assertEquals(1.01325, EnvironmentConverter.hpaToBar(1013.25), 1e-9)
    }

    @Test
    fun gravityAndEquivalentWeight() {
        val marsGravity = 3.721
        val ratio = EnvironmentConverter.gravityRatio(marsGravity)
        assertTrue(ratio in 0.37..0.39)
        val weight = EnvironmentConverter.equivalentWeightKg(60.0, marsGravity)
        assertNotNull(weight)
        assertTrue(weight!! in 22.7..22.9)
        assertNull(EnvironmentConverter.equivalentWeightKg(-5.0, marsGravity))
        assertNull(EnvironmentConverter.equivalentWeightKg(Double.NaN, marsGravity))
        assertNull(EnvironmentConverter.equivalentWeightKg(60.0, 0.0))
        assertNull(EnvironmentConverter.equivalentWeightKg(60.0, -1.0))
    }

    @Test
    fun localDayConversion() {
        val localDays = EnvironmentConverter.earthDayToLocalDays(1.0, 24.6597)
        assertNotNull(localDays)
        assertTrue(localDays!! in 0.97..0.98)
        assertNull(EnvironmentConverter.earthDayToLocalDays(1.0, 0.0))
        assertNull(EnvironmentConverter.earthDayToLocalDays(1.0, Double.NaN))
    }

    @Test
    fun durationRangeFormatting() {
        val minutes = EnvironmentConverter.formatDurationRange(180.0, 1320.0)
        assertNotNull(minutes)
        assertTrue(minutes!!.contains("3"))
        assertTrue(minutes.contains("22"))
        assertTrue(minutes.contains("分钟"))
        val roundTrip = EnvironmentConverter.formatDurationRange(360.0, 2640.0)
        assertNotNull(roundTrip)
        assertTrue(roundTrip!!.contains("6"))
        assertTrue(roundTrip.contains("44"))
        assertTrue(roundTrip.contains("分钟"))

        val galactic = 26670.0 * EnvironmentConverter.JULIAN_YEAR_SECONDS
        assertEquals("约 2.67 万年", EnvironmentConverter.formatDurationRange(galactic, galactic))
        assertEquals("约 1.2–1.4 秒", EnvironmentConverter.formatDurationRange(1.2, 1.4))
        assertNull(EnvironmentConverter.formatDurationRange(-1.0, 10.0))
        assertNull(EnvironmentConverter.formatDurationRange(Double.NaN, 10.0))
        assertNull(EnvironmentConverter.formatDurationRange(null, 10.0))
    }

    @Test
    fun positiveDecimalParsing() {
        assertEquals(60.5, EnvironmentConverter.parsePositiveDecimal("60.5")!!, 1e-9)
        assertEquals(12.0, EnvironmentConverter.parsePositiveDecimal(" 12 ")!!, 1e-9)
        assertNull(EnvironmentConverter.parsePositiveDecimal(""))
        assertNull(EnvironmentConverter.parsePositiveDecimal("abc"))
        assertNull(EnvironmentConverter.parsePositiveDecimal("-1"))
        assertNull(EnvironmentConverter.parsePositiveDecimal("1e13"))
    }

    @Test
    fun negativeTemperatureParsingAndConversions() {
        val parsed = EnvironmentConverter.parseSignedDecimal("-47")
        assertNotNull(parsed)
        assertEquals(-47.0, parsed!!, 1e-9)
        assertEquals(-12.5, EnvironmentConverter.parseSignedDecimal(" -12.5 ")!!, 1e-9)
        assertEquals(47.0, EnvironmentConverter.parseSignedDecimal("47")!!, 1e-9)
        assertNull(EnvironmentConverter.parseSignedDecimal(""))
        assertNull(EnvironmentConverter.parseSignedDecimal("-"))
        assertNull(EnvironmentConverter.parseSignedDecimal("-."))
        assertNull(EnvironmentConverter.parseSignedDecimal("abc"))
        assertNull(EnvironmentConverter.parseSignedDecimal("1e13"))
        assertNull(EnvironmentConverter.parseSignedDecimal("-1e13"))

        assertEquals(226.15, EnvironmentConverter.celsiusToKelvin(-47.0), 1e-9)
        assertEquals(-52.6, EnvironmentConverter.celsiusToFahrenheit(-47.0), 1e-9)
        assertEquals("−47°", EnvironmentConverter.formatConvertedTemperatureC(-47.0, TemperatureUnit.CELSIUS))
        assertEquals("−52.6°F", EnvironmentConverter.formatConvertedTemperatureC(-47.0, TemperatureUnit.FAHRENHEIT))
        assertEquals("226.1K", EnvironmentConverter.formatConvertedTemperatureC(-47.0, TemperatureUnit.KELVIN))
        assertEquals("47°", EnvironmentConverter.formatConvertedTemperatureC(47.0, TemperatureUnit.CELSIUS))

        // 气压与重量仍只接受非负数
        assertEquals(7.4, EnvironmentConverter.parsePositiveDecimal("7.4")!!, 1e-9)
        assertEquals(60.0, EnvironmentConverter.parsePositiveDecimal("60")!!, 1e-9)
        assertNull(EnvironmentConverter.parsePositiveDecimal("-47"))
        assertNull(EnvironmentConverter.parsePositiveDecimal("-"))
    }

    @Test
    fun marsProducesFourGroupsWithoutBannedWords() {
        val mars = baseBody(
            id = "mars",
            gravity = 3.721,
            solarDay = 24.6597,
            sidereal = 24.6229,
            commMin = 180.0,
            commMax = 1320.0,
            pressureHpa = 636.0,
        )
        val groups = buildEnvironmentGroups(mars)
        assertEquals(listOf("温度与气压", "重力与重量", "时间", "通信时延"), groups.map { it.title })
        val text = groups.joinToString("\n") { group ->
            group.title + "\n" + group.rows.joinToString("\n") { "${it.first}:${it.second}" }
        }
        assertFalse(text.contains("通信" + "延迟"))
        assertFalse(text.contains("\u00B7"))
        val commRows = groups.last().rows.toMap()
        assertTrue(commRows["单程"]!!.contains("分钟"))
        assertTrue(commRows["往返"]!!.contains("分钟"))
    }

    @Test
    fun blackHoleOnlyKeepsTemperatureGroup() {
        val blackHole = baseBody(id = "bh_sgr_a")
        val groups = buildEnvironmentGroups(blackHole)
        assertEquals(listOf("温度与气压"), groups.map { it.title })
        val titles = groups.map { it.title }
        assertFalse(titles.contains("重力与重量"))
        assertFalse(titles.contains("时间"))
        assertFalse(titles.contains("通信时延"))
    }

    @Test
    fun titanTidalLockedSolarDayShowsEarthDays() {
        val titan = baseBody(
            id = "titan",
            gravity = 1.352,
            solarDay = 15.945 * 24.0,
            sidereal = 15.945 * 24.0,
        )
        val groups = buildEnvironmentGroups(titan)
        val timeGroup = groups.firstOrNull { it.title == "时间" }
        assertNotNull(timeGroup)
        val solarRow = timeGroup!!.rows.firstOrNull { it.first == "太阳日" }
        assertNotNull(solarRow)
        val value = solarRow!!.second
        assertTrue(value.contains("382.68 小时"))
        assertTrue(value.contains("地球日"))
        assertTrue(value.contains("15.9"))
        assertTrue(value.contains("与公转周期相同"))
        assertTrue(groups.any { it.title == "重力与重量" })
    }

    private fun baseBody(
        id: String,
        gravity: Double? = null,
        solarDay: Double? = null,
        sidereal: Double? = null,
        commMin: Double? = null,
        commMax: Double? = null,
        pressureHpa: Double? = null,
    ) = CelestialBody(
        id = id,
        parentBodyId = id,
        parentNameZh = "测试",
        nameZh = "测试",
        nameEn = "Test",
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = "测试",
        condition = "晴",
        temperatureC = 20,
        highC = 24,
        lowC = 16,
        environmentPill = EnvironmentPill("", PillKind.TEMPERATURE),
        scene = SceneSpec(SceneKind.MARS_TWILIGHT, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        metrics = AtmosphericMetrics(pressureHpa = pressureHpa),
        surfaceGravityMps2 = gravity,
        solarDayHours = solarDay,
        siderealRotationHours = sidereal,
        commDelayOneWaySecondsMin = commMin,
        commDelayOneWaySecondsMax = commMax,
    )
}
