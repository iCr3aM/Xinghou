package com.xinghou.weather.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 设备重启或应用更新后恢复已开启的本地预警检查。 */
class AlertReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val appContext = context.applicationContext
        if (AlertReminderScheduler.enabledNow(appContext)) {
            AlertReminderScheduler.scheduleNext(appContext)
        }
    }
}
