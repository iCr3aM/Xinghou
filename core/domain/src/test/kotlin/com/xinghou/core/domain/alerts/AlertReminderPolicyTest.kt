package com.xinghou.core.domain.alerts

import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind
import com.xinghou.core.model.WeatherAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class AlertReminderPolicyTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun alert(
        id: String = "a1",
        severity: AlertSeverity = AlertSeverity.NOTICE,
        persistent: Boolean = false,
        longTerm: Boolean = false,
        validFromMillis: Long? = null,
        expiresAtMillis: Long? = null,
        title: String = "高温黄色预警",
        body: String = "未来三天最高气温持续在 35° 以上。",
    ): WeatherAlert = WeatherAlert(
        id = id,
        dedupeKey = "key-$id",
        title = title,
        severity = severity,
        updatedAtMillis = 1_767_196_800_000L,
        validFromMillis = validFromMillis,
        expiresAtMillis = expiresAtMillis,
        body = body,
        kind = HazardKind.WARNING,
        category = HazardCategory.THERMAL,
        persistent = persistent,
        longTerm = longTerm,
    )

    @Test
    fun levelForMapsSeverityToFourChannels() {
        assertEquals(AlertReminderLevel.BLUE, AlertReminderPolicy.levelFor(AlertSeverity.INFO))
        assertEquals(AlertReminderLevel.YELLOW, AlertReminderPolicy.levelFor(AlertSeverity.NOTICE))
        assertEquals(AlertReminderLevel.ORANGE, AlertReminderPolicy.levelFor(AlertSeverity.WARN))
        assertEquals(AlertReminderLevel.RED, AlertReminderPolicy.levelFor(AlertSeverity.SEVERE))
        assertEquals(listOf("blue", "yellow", "orange", "red"), AlertReminderLevel.values().map { it.key })
    }

    @Test
    fun quietHoursCoverNightBoundaries() {
        assertFalse(AlertReminderPolicy.isQuietHour(at(27, 21, 59), zone))
        assertTrue(AlertReminderPolicy.isQuietHour(at(27, 22, 0), zone))
        assertTrue(AlertReminderPolicy.isQuietHour(at(28, 6, 59), zone))
        assertFalse(AlertReminderPolicy.isQuietHour(at(28, 7, 0), zone))
    }

    @Test
    fun activeAlertsExcludeEnvironmentFutureAndExpired() {
        val now = at(27, 12)
        val alerts = listOf(
            alert(id = "active", validFromMillis = now - 3_600_000L, expiresAtMillis = now + 3_600_000L),
            alert(id = "future", validFromMillis = now + 3_600_000L),
            alert(id = "expired", expiresAtMillis = now - 1L),
            alert(id = "environment", persistent = true),
            alert(id = "long", longTerm = true),
            alert(id = "open", validFromMillis = null, expiresAtMillis = null),
        )
        assertEquals(
            listOf("active", "long", "open"),
            AlertReminderPolicy.activeAlerts(alerts, now).map { it.id },
        )
    }

    @Test
    fun collectReturnsOnlyNewActiveAlertsWithDestinationPrefix() {
        val now = at(27, 12)
        val active = alert(id = "heat", severity = AlertSeverity.WARN)
        val env = alert(id = "env", persistent = true)
        val targets = listOf(
            AlertReminderTarget("mars_029", "火星", emptyList()),
            AlertReminderTarget("earth_everest", "珠穆朗玛峰", listOf(active, env)),
        )
        val already = setOf("mars_029|other")
        val items = AlertReminderPolicy.collect(targets, now, already, zone)
        assertEquals(1, items.size)
        val item = items.single()
        assertEquals("earth_everest|heat", item.key)
        assertEquals(AlertReminderLevel.ORANGE, item.level)
        assertEquals("高温黄色预警", item.title)
        assertEquals("珠穆朗玛峰：未来三天最高气温持续在 35° 以上。", item.text)

        val repeated = AlertReminderPolicy.collect(targets, now, setOf(item.key), zone)
        assertTrue(repeated.isEmpty())
    }

    @Test
    fun collectIsSilentDuringQuietHours() {
        val now = at(27, 23)
        val targets = listOf(AlertReminderTarget("earth_everest", "珠穆朗玛峰", listOf(alert())))
        assertTrue(AlertReminderPolicy.collect(targets, now, emptySet(), zone).isEmpty())
    }

    @Test
    fun nextNotifiedKeysPrunesExpiredAndKeepsNewOnes() {
        val now = at(27, 12)
        val current = alert(id = "current", expiresAtMillis = now + 3_600_000L)
        val gone = alert(id = "gone", expiresAtMillis = now - 1L)
        val fresh = alert(id = "fresh")
        val targets = listOf(
            AlertReminderTarget("mars_029", "火星", listOf(current, gone)),
        )
        val newItem = AlertReminderItem(
            key = AlertReminderPolicy.keyFor("earth_everest", fresh),
            bodyId = "earth_everest",
            displayTitle = "珠穆朗玛峰",
            alert = fresh,
            level = AlertReminderLevel.YELLOW,
        )
        val keys = AlertReminderPolicy.nextNotifiedKeys(
            targets = targets,
            nowMillis = now,
            previousKeys = setOf(
                AlertReminderPolicy.keyFor("mars_029", current),
                AlertReminderPolicy.keyFor("mars_029", gone),
                AlertReminderPolicy.keyFor("earth_everest", alert(id = "removed")),
            ),
            notifiedNow = listOf(newItem),
        )
        assertEquals(
            setOf(AlertReminderPolicy.keyFor("mars_029", current), newItem.key),
            keys,
        )
    }
}
