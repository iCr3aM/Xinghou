package com.xinghou.weather

import android.app.Application
import com.xinghou.weather.reminder.AlertReminderRunner
import com.xinghou.weather.reminder.AlertReminderScheduler
import com.xinghou.weather.reminder.AlertReminderStore
import com.xinghou.weather.widget.WeatherWidgetUpdater
import com.xinghou.weather.widget.WidgetSnapshotFactory
import com.xinghou.weather.widget.WidgetSnapshotStore
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class XinghouApplication : Application() {
    lateinit var container: XinghouContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = XinghouContainer(this)
        container.applicationScope.launch {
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
            combine(
                container.weatherRepository.observeSelectedBody(),
                container.settingsRepository.observeTemperatureUnit(),
            ) { body, unit -> body to unit }.collect { (body, unit) ->
                if (body == null) return@collect
                val snapshot = WidgetSnapshotFactory.from(body, unit, System.currentTimeMillis())
                val changed = WidgetSnapshotStore(this@XinghouApplication).saveIfChanged(snapshot)
                if (changed) WeatherWidgetUpdater.updateAll(this@XinghouApplication)
            }
        }
    }
}
