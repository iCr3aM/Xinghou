package com.xinghou.core.domain.climate

import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.AtmosphericMetrics
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DetailMetric
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherAlert
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo
import com.xinghou.core.model.WindUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstrumentSnapshotPolicyTest {
    private val kScaleRegex = Regex("\\d\\s*K\\b")

    private fun alert(prob: Int?, calibrated: Boolean, persistent: Boolean = false, id: String = "a") = WeatherAlert(
        id = id, dedupeKey = id, title = "提示", severity = AlertSeverity.INFO,
        updatedAtMillis = 0L, probabilityPct = prob, body = "内容",
        persistent = persistent, probabilityCalibrated = calibrated,
    )

    private fun day(prob: Int?, calibrated: Boolean) = ForecastDay(
        label = "今天", condition = "晴", glyph = WeatherGlyphKind.SUN,
        lowC = 0, highC = 0, probability = prob, probabilityCalibrated = calibrated,
    )

    private fun body(
        forecastKind: String = "NORMAL",
        temperatureKind: TemperatureKind = TemperatureKind.SURFACE,
        primaryMetricLabel: String = "地表温度",
        condition: String = "晴",
        temperatureC: Int = 20,
        extremeTemperatureK: Double? = null,
        details: List<DetailMetric> = listOf(
            DetailMetric("日照与周期", "06:00 / 18:00", "昼长 12 小时"),
            DetailMetric("大气与气压", "1013 hPa", "气压平稳"),
            DetailMetric("天气现象", "晴", "视野开阔"),
            DetailMetric("辐射与紫外线", "UV 中等", "云层较少"),
        ),
        metrics: AtmosphericMetrics = AtmosphericMetrics(),
        alerts: List<WeatherAlert> = emptyList(),
        forecast: List<ForecastDay> = emptyList(),
        wind: WindInfo? = null,
    ) = CelestialBody(
        id = "sample_body", parentBodyId = if (forecastKind == "NORMAL") "mars" else "deep",
        nameZh = "样例地", nameEn = "Sample", bodyType = BodyType.PLANET, landable = true,
        primaryMetricLabel = primaryMetricLabel, temperatureKind = temperatureKind,
        locationName = "样例区", condition = condition, temperatureC = temperatureC,
        highC = temperatureC + 4, lowC = temperatureC - 4,
        environmentPill = EnvironmentPill("晴", PillKind.SUNLIGHT),
        scene = SceneSpec(
            SceneKind.MARS_TWILIGHT, 0xFF000001, 0xFF000002, 0xFF000003,
            0xFF000004, 0xFF000005, 0xFF000006, 0xFF000007, 0xFF000008,
        ),
        forecast = forecast, hourly = emptyList(), details = details, advice = emptyList(),
        metrics = metrics, extremeTemperatureK = extremeTemperatureK, forecastKind = forecastKind,
        wind = wind, alerts = alerts,
    )

    @Test
    fun specialTemperatureValueUsesSelectedUnitAndCaptionStaysClean() {
        val b = body(
            forecastKind = "PROBABILITY",
            temperatureKind = TemperatureKind.ACCRETION_PLASMA,
            primaryMetricLabel = "吸积流电子温度",
            condition = "微耀",
            extremeTemperatureK = 1.0e10,
            details = listOf(
                DetailMetric("温度基准", "吸积流电子温度", "光子环外缘观测面；10^9–10^10 K"),
                DetailMetric("观测层", "光子环外缘", "轨道半径读数"),
            ),
        )
        for (unit in TemperatureUnit.entries) {
            val cards = instrumentCardsFor(b, unit)
            assertEquals(4, cards.size)
            val slot = cards[2]
            assertEquals("观测与温度", slot.title)
            assertEquals(TemperatureFormatter.formatBody(b, unit, compact = true), slot.value)
            assertEquals("吸积流电子温度", slot.caption)
            assertEquals(InstrumentVisual.ARC, slot.visual)
            assertFalse("caption 不得含 K 数字温标: ${slot.caption}", kScaleRegex.containsMatchIn(slot.caption))
            assertFalse(slot.caption.contains("10^9"))
            if (unit != TemperatureUnit.KELVIN) {
                assertFalse("非 K 单位 value 不得残留 K 温标: ${slot.value}", kScaleRegex.containsMatchIn(slot.value))
            }
        }
    }

    @Test
    fun dirtyTemperatureDetailValueNeverLeaksKRangeIntoCaption() {
        val cases = listOf(
            Triple(TemperatureKind.SURFACE, "地表温度", DetailMetric("温度基准", "地表 93.7 K", "93.7 K，气压 1.5 bar")),
            Triple(TemperatureKind.ACCRETION_PLASMA, "吸积盘内缘温度", DetailMetric("温度基准", "吸积盘内缘约 10^7 K", "X 射线吸积盘")),
            Triple(TemperatureKind.PHOTOSPHERE, "光球温度", DetailMetric("温度基准", "光球 3,600±200 K", "红巨星表面")),
        )
        for ((kind, label, metric) in cases) {
            val b = body(
                forecastKind = "DETERMINISTIC", temperatureKind = kind, primaryMetricLabel = label,
                extremeTemperatureK = 93.7, details = listOf(metric),
            )
            val caption = instrumentCardsFor(b, TemperatureUnit.CELSIUS)[2].caption
            assertTrue(caption.isNotBlank())
            assertFalse("caption 残留 K 数字: $caption", kScaleRegex.containsMatchIn(caption))
            assertFalse("caption 残留 10^ 指数: $caption", caption.contains("10^"))
            assertTrue("caption 应为中文物理名称: $caption", caption.any { it in '\u4e00'..'\u9fff' })
            assertNotEquals(kind.name, caption)
        }
    }

    @Test
    fun missingTemperatureDetailFallsBackToChineseTemperatureKind() {
        val b = body(
            forecastKind = "DETERMINISTIC",
            temperatureKind = TemperatureKind.ACCRETION_PLASMA,
            primaryMetricLabel = "吸积流电子温度",
            extremeTemperatureK = 1.0e6,
            details = listOf(DetailMetric("观测层", "光子环外缘", "环直径读数")),
        )
        val caption = instrumentCardsFor(b, TemperatureUnit.FAHRENHEIT)[2].caption
        assertFalse(kScaleRegex.containsMatchIn(caption))
        assertFalse(caption.contains("ACCRETION"))
        assertTrue(caption.any { it in '\u4e00'..'\u9fff' })
    }

    @Test
    fun activitySlotUsesFixedHalfAndMonitoringForUncalibratedProbability() {
        val b = body(
            forecastKind = "PROBABILITY",
            condition = "微耀",
            forecast = listOf(day(72, calibrated = false)),
            alerts = listOf(alert(88, calibrated = true, persistent = true, id = "p")),
        )
        val slot = instrumentCardsFor(b, TemperatureUnit.CELSIUS)[1]
        assertEquals("活动与概率", slot.title)
        assertEquals("微耀", slot.value)
        assertEquals("监测中", slot.caption)
        assertEquals(0.5f, slot.fraction, 0.0001f)
        assertNotEquals(0.72f, slot.fraction)
        assertEquals(InstrumentVisual.SCALE, slot.visual)
    }

    @Test
    fun activitySlotUsesCalibratedProbabilityWhenAvailable() {
        val uncal = ForecastDay(
            label = "今天", condition = "晴", glyph = WeatherGlyphKind.SUN,
            lowC = 10, highC = 20, probability = 72, probabilityCalibrated = false,
        )
        val cal = uncal.copy(probabilityCalibrated = true)
        val b = body(forecastKind = "PROBABILITY", condition = "耀发", forecast = listOf(cal))
        val slot = instrumentCardsFor(b, TemperatureUnit.CELSIUS)[1]
        assertEquals(probabilityDisplayText(72), slot.caption)
        assertEquals("概率 72%", slot.caption)
        assertEquals(0.72f, slot.fraction, 0.0001f)

        val withAlerts = b.copy(
            alerts = listOf(
                alert(88, calibrated = true, persistent = true, id = "p"),
                alert(30, calibrated = false, persistent = false, id = "u"),
                alert(45, calibrated = true, persistent = false, id = "c"),
            ),
        )
        val slot2 = instrumentCardsFor(withAlerts, TemperatureUnit.CELSIUS)[1]
        assertEquals("概率 45%", slot2.caption)
        assertEquals(0.45f, slot2.fraction, 0.0001f)
    }

    @Test
    fun deterministicSpecialWithoutCalibratedProbabilityShowsRhythmSteady() {
        val b = body(
            forecastKind = "DETERMINISTIC",
            condition = "吸积稳定",
            forecast = listOf(day(40, calibrated = false)),
        )
        val slot = instrumentCardsFor(b, TemperatureUnit.CELSIUS)[1]
        assertEquals("周期节律平稳", slot.caption)
        assertEquals(0.5f, slot.fraction, 0.0001f)
    }

    @Test
    fun specialPeriodAndWindSlotsPreserveDirectionAndVisuals() {
        val wind = WindInfo(12.0, WindUnit.MPS, directionDeg = 90)
        val b = body(
            forecastKind = "DETERMINISTIC",
            details = listOf(
                DetailMetric("温度基准", "等离子体温度", "测量层"),
                DetailMetric("周期", "162.4 天进动", "轨道周期"),
            ),
            wind = wind,
        )
        val cards = instrumentCardsFor(b, TemperatureUnit.CELSIUS)
        assertEquals("周期与节律", cards[0].title)
        assertEquals("162.4 天进动", cards[0].value)
        assertEquals(InstrumentVisual.HORIZON, cards[0].visual)
        assertEquals("流动与风场", cards[3].title)
        assertEquals(wind.shortText(), cards[3].value)
        assertEquals(InstrumentVisual.COMPASS, cards[3].visual)
        assertEquals(90, cards[3].directionDeg)

        val noDir = instrumentCardsFor(b.copy(wind = WindInfo(5.0, WindUnit.MPS, directionDeg = null)), TemperatureUnit.CELSIUS)[3]
        assertEquals(InstrumentVisual.SCALE, noDir.visual)
        assertNull(noDir.directionDeg)
    }

    @Test
    fun normalBodyKeepsOriginalFourCardsAndMetrics() {
        val b = body(
            forecastKind = "NORMAL",
            metrics = AtmosphericMetrics(
                pressureHpa = 1013.0, humidityPct = 45.0, visibilityKm = 10.0,
                uvIndex = 6.0, radiationLevel = "UV 强",
            ),
        )
        val cards = instrumentCardsFor(b, TemperatureUnit.FAHRENHEIT)
        assertEquals(listOf("日照与周期", "大气与气压", "天气现象", "辐射与紫外线"), cards.map { it.title })
        assertEquals(
            listOf(InstrumentVisual.HORIZON, InstrumentVisual.PRESSURE, InstrumentVisual.SCALE, InstrumentVisual.SCALE),
            cards.map { it.visual },
        )
        assertTrue(cards[1].value.contains("1013"))
        assertTrue(cards[1].caption.contains("湿度 45%"))
        assertEquals(5, cards[3].segments)

        val vacuum = instrumentCardsFor(b.copy(metrics = AtmosphericMetrics()), TemperatureUnit.CELSIUS)[1]
        assertEquals("无大气", vacuum.value)
        assertEquals(0f, vacuum.fraction, 0.0001f)
    }
}
