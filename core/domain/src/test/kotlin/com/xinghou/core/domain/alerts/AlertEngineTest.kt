package com.xinghou.core.domain.alerts

import com.xinghou.core.model.AlertCertainty
import com.xinghou.core.model.AlertInput
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind
import com.xinghou.core.model.WindInfo
import com.xinghou.core.model.WindUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AlertEngineTest {
    private val now = Instant.parse("2026-12-25T06:00:00Z").toEpochMilli()

    private fun base(bodyId: String, parent: String) = AlertInput(
        bodyId = bodyId,
        parentBodyId = parent,
        condition = "晴",
        temperatureC = 20,
        highC = 24,
        lowC = 16,
        localHour = 12,
    )

    @Test
    fun `earth heat uses national yellow orange red thresholds`() {
        val orange = AlertEngine.generate(base("earth_x", "earth").copy(highC = 37), now)
        assertTrue(orange.any { it.title == "高温橙色预警" && it.severity == AlertSeverity.WARN && it.kind == HazardKind.WARNING })

        val red = AlertEngine.generate(base("earth_x", "earth").copy(highC = 40), now)
        assertTrue(red.any { it.title == "高温红色预警" && it.severity == AlertSeverity.SEVERE })

        val just35 = AlertEngine.generate(base("earth_x", "earth").copy(highC = 35, forecastHighsC = listOf(35)), now)
        assertTrue(just35.none { it.title.contains("高温黄色预警") })
        assertTrue(just35.any { it.title == "高温风险" && it.kind == HazardKind.RISK })

        val yellow3 = AlertEngine.generate(
            base("earth_x", "earth").copy(highC = 35, forecastHighsC = listOf(35, 36, 35)),
            now,
        )
        assertTrue(yellow3.any { it.title == "高温黄色预警" && it.severity == AlertSeverity.NOTICE })
    }

    @Test
    fun `earth cold wave needs drop and temperature threshold`() {
        val input = base("earth_x", "earth").copy(
            highC = 5, lowC = 0, yesterdayLowC = 12, forecastLowsC = listOf(0, -1, 2),
        )
        val alerts = AlertEngine.generate(input, now)
        assertTrue(alerts.any { it.title == "寒潮橙色预警" && it.severity == AlertSeverity.WARN })

        val noDrop = input.copy(yesterdayLowC = 1)
        val none = AlertEngine.generate(noDrop, now)
        assertTrue(none.none { it.title.contains("寒潮") })
        // 常年低温且无明显降温时不再生成「降温风险」卡
        assertTrue(none.none { it.title == "降温风险" })
        val steadyCold = AlertEngine.generate(
            base("earth_x", "earth").copy(highC = 2, lowC = -3, yesterdayLowC = -2, forecastLowsC = List(15) { -3 }),
            now,
        )
        assertTrue(steadyCold.none { it.title == "降温风险" || it.title.contains("寒潮") })
    }

    @Test
    fun `earth precipitation is a risk tip without fake probability and wind stays official blue`() {
        val input = base("earth_x", "earth").copy(
            condition = "中雨", highC = 10, lowC = 6, precipProbabilityPct = 80,
            wind = WindInfo(12.0, WindUnit.MPS, 135),
        )
        val alerts = AlertEngine.generate(input, now)
        val precip = alerts.first { it.title == "降水风险" }
        assertEquals(HazardKind.RISK, precip.kind)
        assertEquals(AlertCertainty.OBSERVED, precip.certainty)
        assertTrue(alerts.any { it.title == "大风蓝色预警" && it.severity == AlertSeverity.INFO })
        assertTrue(alerts.all { it.probabilityPct == null })
    }

    @Test
    fun `titan methane rain triggers in rain phase but not in cloud phase`() {
        val rain = AlertInput(
            bodyId = "titan", parentBodyId = "titan", condition = "甲烷雨",
            temperatureC = 0, highC = 0, lowC = 0, precipProbabilityPct = 65,
            extremeTemperatureK = 93.7,
        )
        val alerts = AlertEngine.generate(rain, now)
        assertTrue(alerts.any { it.title == "甲烷雨风险" && it.kind == HazardKind.RISK && it.category == HazardCategory.ATMOSPHERE })

        val cloudy = rain.copy(condition = "甲烷云", precipProbabilityPct = 15)
        assertTrue(AlertEngine.generate(cloudy, now).none { it.title == "甲烷雨风险" })
    }

    @Test
    fun `venus and giants become persistent environment tips not daily official warnings`() {
        val venus = AlertEngine.generate(base("venus_009", "venus").copy(model = "VENUS"), now)
        assertTrue(venus.isNotEmpty())
        assertTrue(venus.all { it.kind == HazardKind.RISK && it.persistent })
        assertTrue(venus.none { it.title.contains("预警") })

        val jupiter = AlertEngine.generate(
            base("jupiter_044", "jupiter").copy(model = "GIANT", wind = WindInfo(120.0, WindUnit.MPS, null, "纬向风 120 m/s")),
            now,
        )
        assertTrue(jupiter.any { it.title == "强风环境提示" && it.persistent })
    }

    @Test
    fun `updated timestamp is stable while content unchanged and expiry is onset plus duration`() {
        val input = base("mars_029", "mars").copy(dustTau = 4.0, dustLevel = 1f, visibilityKm = 5.0)
        val first = AlertEngine.generate(input, now)
        val later = AlertEngine.generate(input, now + 60_000L, previous = first.associateBy { it.dedupeKey })
        assertEquals(first.first().updatedAtMillis, later.first().updatedAtMillis)
        assertEquals(first.first().expiresAtMillis, later.first().expiresAtMillis)
        assertEquals(first.first().validFromMillis, later.first().validFromMillis)
        val alert = first.first()
        assertEquals(now, alert.validFromMillis)
        assertEquals(now + 8 * 3_600_000L, alert.expiresAtMillis)
        assertEquals("已生效", alert.onsetText)

        val changed = AlertEngine.generate(input.copy(lowC = -120), now + 120_000L, previous = first.associateBy { it.dedupeKey })
        assertTrue(changed.any { it.title == "严寒风险" && it.updatedAtMillis == now + 120_000L })

        val afterExpiry = AlertEngine.generate(input, now + 11 * 3_600_000L, previous = first.associateBy { it.dedupeKey })
        assertTrue(afterExpiry.first().updatedAtMillis == now + 11 * 3_600_000L)
    }

    @Test
    fun `ongoing hazards say effective with end time while future hazards say expected onset`() {
        val raining = AlertEngine.generate(
            base("earth_x", "earth").copy(condition = "中雨", highC = 10, lowC = 6, precipProbabilityPct = 80),
            now,
        )
        val precipNow = raining.first { it.title == "降水风险" }
        assertTrue(precipNow.onsetText!!.contains("已生效"))
        assertTrue(!precipNow.onsetText!!.contains("预计"))
        assertTrue(precipNow.body.contains("正在降水"))
        assertEquals(now, precipNow.validFromMillis)

        val futurePrecip = AlertEngine.generate(
            base("earth_x", "earth").copy(condition = "晴", highC = 10, lowC = 6, precipProbabilityPct = 80),
            now,
        )
        val precipFuture = futurePrecip.first { it.title == "降水风险" }
        assertEquals("预计 1 小时后影响", precipFuture.onsetText)
        assertEquals(now + 3_600_000L, precipFuture.validFromMillis)

        val iron = AlertEngine.generate(
            base("kelt_9b", "kelt_9b").copy(model = "EXOPLANET", condition = "铁雨 傍晚", forecastKind = "DETERMINISTIC"),
            now,
        )
        val rain = iron.first { it.title == "铁雨风险" }
        assertEquals("已生效", rain.onsetText)

        val cold = AlertEngine.generate(
            base("moon", "moon").copy(model = "MOON", lowC = -180, highC = 110, diurnalRangeK = 30.0),
            now,
        )
        assertTrue(cold.filter { it.title == "夜面严寒风险" }.all { it.onsetText?.contains("已生效") == true })
        // 无大气天体昼面持续高温，文案不使用地球式的「避开正午」
        val heat = cold.first { it.title == "昼面高温风险" }
        assertTrue("无大气高温提示不应出现正午口径: ${heat.action}", heat.action?.contains("正午") == false)
        assertTrue(heat.action?.contains("昼面") == true)
    }

    @Test
    fun `earth hot forecast later in 15 days does not trigger orange today`() {
        val alerts = AlertEngine.generate(
            base("earth_x", "earth").copy(highC = 30, forecastHighsC = listOf(30, 38, 41)),
            now,
        )
        assertTrue(alerts.none { it.title.contains("高温橙色预警") || it.title.contains("高温红色预警") })
    }

    @Test
    fun `thermal risks become long term only when forecast keeps meeting threshold`() {
        val everest = base("earth_everest", "earth").copy(
            condition = "晴", highC = -28, lowC = -42,
            forecastHighsC = List(15) { -27 }, forecastLowsC = List(15) { -41 },
            elevationM = 8849.0,
        )
        val alerts = AlertEngine.generate(everest, now)
        val cold = alerts.first { it.title == "严寒风险" }
        assertTrue(cold.longTerm)
        assertFalse(cold.persistent)
        assertNull(cold.expiresAtMillis)
        assertNull(cold.onsetText)
        assertEquals("earth_everest:earth_cold:long:${AlertSeverity.NOTICE.name}", cold.id)
        assertEquals("长期风险", alertLabelText(alertLabelKind(cold)))

        val warming = everest.copy(forecastLowsC = listOf(-41, -41, -10, -5))
        val timed = AlertEngine.generate(warming, now).first { it.title == "严寒风险" }
        assertFalse(timed.longTerm)
        assertEquals(now + 10 * 3_600_000L, timed.expiresAtMillis)
        assertEquals("已生效", timed.onsetText)

        val missingForecast = everest.copy(forecastLowsC = emptyList())
        assertFalse(AlertEngine.generate(missingForecast, now).first { it.title == "严寒风险" }.longTerm)
    }

    @Test
    fun `moon and mars persistent thermal thresholds and long term dedupe are stable across days`() {
        val moon = base("moon_017", "moon").copy(
            model = "MOON", highC = 112, lowC = -184, diurnalRangeK = 266.0, radiationLevel = "辐射 强",
            forecastHighsC = List(15) { 111 }, forecastLowsC = List(15) { -183 },
        )
        val moonAlerts = AlertEngine.generate(moon, now)
        assertTrue(moonAlerts.first { it.title == "极端昼夜温差风险" }.longTerm)
        // 同一热环境只保留一条主风险，不再叠加昼面高温/夜面严寒
        assertTrue(moonAlerts.none { it.title == "昼面高温风险" || it.title == "夜面严寒风险" })
        assertTrue(moonAlerts.first { it.title == "强辐射风险" }.persistent)
        assertTrue(moonAlerts.first { it.title == "无大气环境提示" }.persistent)
        // 限时风险排在长期风险之前，环境提示最后
        val order = moonAlerts.map { when { it.persistent -> 2; it.longTerm -> 1; else -> 0 } }
        assertEquals(order.sorted(), order)

        val nextDay = AlertEngine.generate(moon, now + 86_400_000L, previous = moonAlerts.associateBy { it.dedupeKey })
        val before = moonAlerts.first { it.title == "极端昼夜温差风险" }
        val after = nextDay.first { it.title == "极端昼夜温差风险" }
        assertEquals(before.dedupeKey, after.dedupeKey)
        assertEquals(before.updatedAtMillis, after.updatedAtMillis)

        val mars = base("mars_029", "mars").copy(
            highC = -20, lowC = -95, diurnalRangeK = 75.0,
            forecastHighsC = List(15) { -20 }, forecastLowsC = List(15) { -95 },
        )
        val marsAlerts = AlertEngine.generate(mars, now)
        assertTrue(marsAlerts.first { it.title == "严寒风险" }.longTerm)
        assertTrue(marsAlerts.first { it.title == "昼夜温差风险" }.longTerm)
    }

    @Test
    fun `sorting puts severe before notice and warnings before watch`() {
        val alerts = AlertEngine.generate(
            base("earth_x", "earth").copy(highC = 40, wind = WindInfo(35.0, WindUnit.MPS, 90)),
            now,
        )
        assertEquals(AlertSeverity.SEVERE, alerts.first().severity)
        val kinds = AlertEngine.generate(
            base("bh_sgr_a", "bh_sgr_a").copy(forecastKind = "PROBABILITY", condition = "监测中", model = ""),
            now,
        )
        assertTrue(kinds.any { it.kind == HazardKind.WATCH })
        assertTrue(kinds.all { it.probabilityPct == null })
    }

    @Test
    fun `mars dust and wind compound raises severity and airless emits environment tips`() {
        val mars = AlertEngine.generate(
            base("mars_029", "mars").copy(dustTau = 4.0, dustLevel = 1f, wind = WindInfo(22.0, WindUnit.MPS, 270)),
            now,
        )
        val dust = mars.first { it.title == "强沙尘风险" }
        assertEquals(AlertSeverity.SEVERE, dust.severity)

        val moon = AlertEngine.generate(
            base("moon_017", "moon").copy(model = "MOON", highC = 82, lowC = -184, diurnalRangeK = 266.0, radiationLevel = "辐射 强"),
            now,
        )
        assertTrue(moon.any { it.title == "极端昼夜温差风险" })
        assertTrue(moon.any { it.title == "强辐射风险" && it.persistent })
        assertTrue(moon.any { it.title == "无大气环境提示" && it.persistent })
        assertFalse(moon.any { it.probabilityPct != null })
    }

    @Test
    fun `ordinary light rain is not turned into an alert card`() {
        val drizzle = AlertEngine.generate(
            base("earth_x", "earth").copy(condition = "小雨", highC = 18, lowC = 12, precipProbabilityPct = 55),
            now,
        )
        assertTrue(drizzle.none { it.title == "降水风险" })

        val snow = AlertEngine.generate(
            base("earth_x", "earth").copy(condition = "降雪", highC = -3, lowC = -8, precipProbabilityPct = 80),
            now,
        )
        assertTrue(snow.any { it.title == "降雪风险" })
    }

    @Test
    fun `thunderstorm uses thunder risk copy with lightning safety action`() {
        val thunder = AlertEngine.generate(
            base("earth_x", "earth").copy(condition = "雷阵雨", highC = 28, lowC = 22, precipProbabilityPct = 85),
            now,
        )
        val risk = thunder.first { it.title == "雷雨风险" }
        assertTrue(risk.action?.contains("远离大树") == true)
        assertTrue(risk.body?.contains("雷电") == true)
    }
}
