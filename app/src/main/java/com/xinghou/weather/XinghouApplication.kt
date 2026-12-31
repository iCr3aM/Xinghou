package com.xinghou.weather

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import com.xinghou.weather.reminder.AlertReminderRunner
import com.xinghou.weather.reminder.AlertReminderScheduler
import com.xinghou.weather.reminder.AlertReminderStore
import com.xinghou.weather.widget.WeatherWidgetProvider
import com.xinghou.weather.widget.WeatherWidgetUpdater
import com.xinghou.weather.widget.WidgetSnapshotFactory
import com.xinghou.weather.widget.WidgetSnapshotStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class XinghouApplication : Application() {
    lateinit var container: XinghouContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = XinghouContainer(this)
        // 对齐系统级启动优化：首帧前不做预警/桌面小组件调度与落盘，避免与目录加载、首屏组合争抢主线程/IO。
        container.applicationScope.launch {
            delay(STARTUP_DEFERRED_WORK_MS)
            var previous: Boolean? = null
            container.settingsRepository.observeAlertRemindersEnabled().collect { enabled ->
                if (enabled) {
                    if (previous == false) AlertReminderRunner.run(this@XinghouApplication, container)
                    AlertReminderScheduler.scheduleNext(this@XinghouApplication)
                } else {
                    AlertReminderScheduler.cancel(this@XinghouApplication)
                    AlertReminderStore(this@XinghouApplication).clear()
                }
                previous = enabled
            }
        }
        container.applicationScope.launch {
            delay(STARTUP_DEFERRED_WORK_MS)
            combine(
                container.weatherRepository.observeSelectedBody(),
                container.settingsRepository.observeTemperatureUnit(),
            ) { body, unit -> body to unit }.collect { (body, unit) ->
                if (body == null) return@collect
                // 未放置桌面小组件时不读写本地卡片数据，避免冷启动无谓磁盘开销。
                val manager = AppWidgetManager.getInstance(this@XinghouApplication)
                val ids = manager.getAppWidgetIds(
                    ComponentName(this@XinghouApplication, WeatherWidgetProvider::class.java),
                )
                if (ids.isEmpty()) return@collect
                val snapshot = WidgetSnapshotFactory.from(body, unit, System.currentTimeMillis())
                val changed = WidgetSnapshotStore(this@XinghouApplication).saveIfChanged(snapshot)
                if (changed) WeatherWidgetUpdater.updateAll(this@XinghouApplication, ids)
            }
        }
    }

    private companion object {
        const val STARTUP_DEFERRED_WORK_MS = 1200L
    }
}
