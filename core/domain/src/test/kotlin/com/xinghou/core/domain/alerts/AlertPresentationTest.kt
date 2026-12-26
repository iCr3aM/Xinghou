package com.xinghou.core.domain.alerts

import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.WeatherAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class AlertPresentationTest {

    private fun alert(
        id: String,
        kind: HazardKind = HazardKind.WARNING,
        persistent: Boolean = false,
        longTerm: Boolean = false,
        probabilityPct: Int? = null,
        calibrated: Boolean = false,
        updatedAtMillis: Long = 1_767_196_800_000L,
        expiresAtMillis: Long? = null,
        onsetText: String? = null,
    ): WeatherAlert = WeatherAlert(
        id = id,
        dedupeKey = "k-$id",
        title = "标题 $id",
        severity = AlertSeverity.NOTICE,
        updatedAtMillis = updatedAtMillis,
        expiresAtMillis = expiresAtMillis,
        onsetText = onsetText,
        probabilityPct = probabilityPct,
        body = "正文 $id",
        action = "行动 $id",
        kind = kind,
        category = HazardCategory.WIND,
        persistent = persistent,
        longTerm = longTerm,
        probabilityCalibrated = calibrated,
    )

    private fun body(id: String): CelestialBody = CelestialBody(
        id = id,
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
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
    )

    @Test
    fun labelKindPrefersEnvironmentForPersistentAndMapsAllKinds() {
        assertEquals(AlertLabelKind.ENVIRONMENT, alertLabelKind(alert("a", kind = HazardKind.WARNING, persistent = true)))
        assertEquals(AlertLabelKind.LONG_TERM, alertLabelKind(alert("lt", kind = HazardKind.RISK, longTerm = true)))
        assertEquals(AlertLabelKind.ENVIRONMENT, alertLabelKind(alert("pe", kind = HazardKind.RISK, persistent = true, longTerm = true)))
        assertEquals(AlertLabelKind.WARNING, alertLabelKind(alert("b", kind = HazardKind.WARNING)))
        assertEquals(AlertLabelKind.RISK, alertLabelKind(alert("c", kind = HazardKind.RISK)))
        assertEquals(AlertLabelKind.WATCH, alertLabelKind(alert("d", kind = HazardKind.WATCH)))
        assertEquals("预警", alertLabelText(AlertLabelKind.WARNING))
        assertEquals("风险提示", alertLabelText(AlertLabelKind.RISK))
        assertEquals("监测", alertLabelText(AlertLabelKind.WATCH))
        assertEquals("长期风险", alertLabelText(AlertLabelKind.LONG_TERM))
        assertEquals("环境提示", alertLabelText(AlertLabelKind.ENVIRONMENT))
    }

    @Test
    fun longTermAlertMetaKeepsOnlyUpdateTime() {
        val now = Instant.parse("2026-01-01T10:00:00Z").toEpochMilli()
        val lt = alert("lt", kind = HazardKind.RISK, longTerm = true)
        val parts = alertMetaParts(lt, now)
        assertEquals(1, parts.size)
        assertTrue(parts.single().endsWith("更新"))
        assertFalse(parts.joinToString(" / ").contains("结束"))
    }

    @Test
    fun metaPartsFilterUncalibratedProbabilityAndIncludeExpiry() {
        val zone = ZoneId.systemDefault()
        val now = Instant.parse("2026-01-01T10:00:00Z").toEpochMilli()
        val uncalibrated = alert("u", probabilityPct = 80, calibrated = false)
        val parts = alertMetaParts(uncalibrated, now)
        assertTrue(parts.any { it.endsWith("更新") })
        assertTrue(parts.none { it.contains("概率") })

        val calibrated = alert("c", probabilityPct = 80, calibrated = true)
        assertTrue(alertMetaParts(calibrated, now).contains("概率 80%"))

        val updated = Instant.ofEpochMilli(calibrated.updatedAtMillis).atZone(zone)
        val sameDayEnd = updated.toLocalDate().atTime(23, 30).atZone(zone).toInstant().toEpochMilli()
        val sameDayParts = alertMetaParts(
            alert("e", onsetText = "约 2 小时后增强", expiresAtMillis = sameDayEnd),
            calibrated.updatedAtMillis,
        )
        assertTrue(sameDayParts.any { it.startsWith("至 ") })
        assertTrue(sameDayParts.any { it.contains("约 2 小时后增强") })

        val nextDayEnd = updated.toLocalDate().plusDays(1).atTime(6, 5).atZone(zone).toInstant().toEpochMilli()
        val crossDayParts = alertMetaParts(alert("f", expiresAtMillis = nextDayEnd), calibrated.updatedAtMillis)
        assertTrue(crossDayParts.any { it.endsWith("结束") && it.contains("月") })
        val all = (sameDayParts + crossDayParts).joinToString(" / ")
        assertFalse(all.contains('\u00B7'))
        assertFalse(all.contains("预计"))
        assertFalse(all.contains("模" + "拟"))
    }

    @Test
    fun resolveAlertInitialIndexHandlesHitMissPersistentAndEmpty() {
        val active = alert("active")
        val persistent = alert("env", kind = HazardKind.RISK, persistent = true)
        val list = listOf(active, persistent)
        assertEquals(1, resolveAlertInitialIndex(list, "env"))
        assertEquals(0, resolveAlertInitialIndex(list, "active"))
        assertNull(resolveAlertInitialIndex(list, "missing"))
        assertEquals(1, resolveAlertInitialIndex(list, null))
        assertNull(resolveAlertInitialIndex(listOf(active), null))
        assertNull(resolveAlertInitialIndex(emptyList(), "x"))
        assertNull(resolveAlertInitialIndex(emptyList(), null))
    }

    @Test
    fun orderedAlertIdsPutActiveFirstThenEnvironment() {
        val a = alert("persistentA", kind = HazardKind.RISK, persistent = true)
        val b = alert("activeB")
        val c = alert("activeC")
        val original = listOf(a, b, c)
        assertEquals(listOf("activeB", "activeC", "persistentA"), orderedAlertIdsForDetail(original))
        val targetId = original.getOrNull(2)?.id
        assertEquals("activeC", targetId)
        assertEquals(1, orderedAlertIdsForDetail(original).indexOf(targetId))
    }

    @Test
    fun homeOverlayVisibilityAndBodyResolution() {
        assertFalse(HomeOverlay.None.isVisible)
        assertTrue(HomeOverlay.FifteenDay.isVisible)
        assertTrue(HomeOverlay.Environment.isVisible)
        assertTrue(HomeOverlay.LifeAdvice(LifeAdvice(label = "建议")).isVisible)
        val pages = listOf(body("p1"), body("p2"))
        val overlay = HomeOverlay.Alerts(initialAlertId = "a1", bodyId = "p2")
        assertTrue(overlay.isVisible)
        assertEquals("p2", bodyForOverlay(pages, overlay, pages[0]).id)
        assertEquals("p1", bodyForOverlay(pages, HomeOverlay.Alerts("a1", "gone"), pages[0]).id)
        assertEquals("p1", bodyForOverlay(pages, HomeOverlay.None, pages[0]).id)
    }
}
