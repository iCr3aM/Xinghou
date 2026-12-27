package com.xinghou.weather.reminder

import android.content.Context
import com.xinghou.core.domain.alerts.AlertReminderPolicy
import com.xinghou.core.domain.alerts.AlertReminderTarget
import com.xinghou.weather.XinghouContainer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 本地预警检查：完全离线，读取已添加目的地与当前目的地的预警输出，
 * 按静默时段、生效窗口与去重键决定是否发送通知。
 */
object AlertReminderRunner {
    private val mutex = Mutex()

    suspend fun run(context: Context, container: XinghouContainer) {
        mutex.withLock {
            if (!container.settingsRepository.alertRemindersEnabledNow()) return
            if (!AlertReminderNotifications.canPost(context)) return
            val now = System.currentTimeMillis()
            if (AlertReminderPolicy.isQuietHour(now)) return

            val bodies = runCatching { container.weatherRepository.snapshotSavedBodies(now) }
                .getOrNull()
                .orEmpty()
            if (bodies.isEmpty()) return
            val targets = bodies.map { AlertReminderTarget(it.id, it.displayTitle, it.alerts) }
            val store = AlertReminderStore(context)
            val previous = store.notifiedKeys()
            val items = AlertReminderPolicy.collect(targets, now, previous)
            items.forEach { AlertReminderNotifications.post(context, it) }
            store.saveNotifiedKeys(
                AlertReminderPolicy.nextNotifiedKeys(targets, now, previous, items),
            )
        }
    }
}
