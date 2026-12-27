package com.xinghou.core.domain.alerts

import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.WeatherAlert
import java.time.Instant
import java.time.ZoneId

/** 通知渠道级别：按预警严重度分蓝、黄、橙、红四档。 */
enum class AlertReminderLevel(val key: String) {
    BLUE("blue"),
    YELLOW("yellow"),
    ORANGE("orange"),
    RED("red"),
}

data class AlertReminderTarget(
    val bodyId: String,
    val displayTitle: String,
    val alerts: List<WeatherAlert>,
)

data class AlertReminderItem(
    val key: String,
    val bodyId: String,
    val displayTitle: String,
    val alert: WeatherAlert,
    val level: AlertReminderLevel,
) {
    val title: String get() = alert.title

    val text: String
        get() = if (displayTitle.isBlank()) alert.body else "$displayTitle：${alert.body}"
}

/**
 * 预警提醒的纯策略：级别映射、静默时段、生效窗口过滤与去重。
 * 不依赖 Android，供后台检查与单元测试共用。
 */
object AlertReminderPolicy {
    const val QUIET_START_HOUR = 22
    const val QUIET_END_HOUR = 7

    fun levelFor(severity: AlertSeverity): AlertReminderLevel = when (severity) {
        AlertSeverity.INFO -> AlertReminderLevel.BLUE
        AlertSeverity.NOTICE -> AlertReminderLevel.YELLOW
        AlertSeverity.WARN -> AlertReminderLevel.ORANGE
        AlertSeverity.SEVERE -> AlertReminderLevel.RED
    }

    fun keyFor(bodyId: String, alert: WeatherAlert): String = "$bodyId|${alert.id}"

    fun isQuietHour(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val hour = Instant.ofEpochMilli(nowMillis).atZone(zone).hour
        return hour >= QUIET_START_HOUR || hour < QUIET_END_HOUR
    }

    /** 当前已生效、未过期且非常驻环境提示的提醒。 */
    fun activeAlerts(alerts: List<WeatherAlert>, nowMillis: Long): List<WeatherAlert> =
        alerts.filter { alert ->
            val from = alert.validFromMillis
            val until = alert.expiresAtMillis
            !alert.persistent &&
                (from == null || from <= nowMillis) &&
                (until == null || until > nowMillis)
        }

    /** 收集尚未提醒过的当前生效预警；静默时段不产生任何提醒。 */
    fun collect(
        targets: List<AlertReminderTarget>,
        nowMillis: Long,
        notifiedKeys: Set<String>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<AlertReminderItem> {
        if (isQuietHour(nowMillis, zone)) return emptyList()
        val out = mutableListOf<AlertReminderItem>()
        targets.forEach { target ->
            activeAlerts(target.alerts, nowMillis).forEach { alert ->
                val key = keyFor(target.bodyId, alert)
                if (key !in notifiedKeys) {
                    out += AlertReminderItem(
                        key = key,
                        bodyId = target.bodyId,
                        displayTitle = target.displayTitle,
                        alert = alert,
                        level = levelFor(alert.severity),
                    )
                }
            }
        }
        return out
    }

    /** 结束时只保留仍生效的旧键与本次新提醒键；提醒消失或过期后再次出现可重新提醒。 */
    fun nextNotifiedKeys(
        targets: List<AlertReminderTarget>,
        nowMillis: Long,
        previousKeys: Set<String>,
        notifiedNow: List<AlertReminderItem> = emptyList(),
    ): Set<String> {
        val activeKeys = targets.flatMap { target ->
            activeAlerts(target.alerts, nowMillis).map { keyFor(target.bodyId, it) }
        }.toSet()
        return (previousKeys intersect activeKeys) + notifiedNow.map { it.key }
    }
}
