package com.xinghou.weather

import android.app.Application
import com.xinghou.weather.reminder.AlertReminderRunner
import com.xinghou.weather.reminder.AlertReminderScheduler
import com.xinghou.weather.reminder.AlertReminderStore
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
    }
}
