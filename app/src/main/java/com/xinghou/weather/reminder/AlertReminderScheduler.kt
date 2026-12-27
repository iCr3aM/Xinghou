package com.xinghou.weather.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** 开启预警提醒时登记本地周期检查，关闭时撤销；使用平台定时器，不申请网络权限。 */
object AlertReminderScheduler {
    const val INTERVAL_MILLIS = 30L * 60L * 1000L
    internal const val REQUEST_CODE = 4201

    fun enabledNow(context: Context): Boolean {
        val container = (context.applicationContext as? com.xinghou.weather.XinghouApplication)?.container
        return container?.settingsRepository?.alertRemindersEnabledNow() == true
    }

    fun scheduleNext(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = alarmIntent(appContext)
        val triggerAt = System.currentTimeMillis() + INTERVAL_MILLIS
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = alarmIntent(appContext)
        runCatching { alarmManager.cancel(pendingIntent) }
        pendingIntent.cancel()
    }

    private fun alarmIntent(context: Context): PendingIntent {
        val intent = Intent(context, AlertReminderReceiver::class.java).apply {
            action = AlertReminderReceiver.ACTION_CHECK
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
