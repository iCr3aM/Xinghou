package com.xinghou.weather.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.xinghou.weather.XinghouApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 定时检查广播：离线计算预警后安排下一次检查。 */
class AlertReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val container = (appContext as? XinghouApplication)?.container ?: return
        if (!container.settingsRepository.alertRemindersEnabledNow()) {
            AlertReminderScheduler.cancel(appContext)
            return
        }
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                AlertReminderRunner.run(appContext, container)
            } finally {
                AlertReminderScheduler.scheduleNext(appContext)
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_CHECK = "com.xinghou.weather.ALERT_REMINDER_CHECK"
    }
}
