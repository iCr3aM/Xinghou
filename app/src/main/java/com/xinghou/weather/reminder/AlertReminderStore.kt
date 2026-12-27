package com.xinghou.weather.reminder

import android.content.Context

/** 已提醒过的提醒键，仅保存在本机 SharedPreferences，不涉及联网。 */
class AlertReminderStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("xinghou_reminders", Context.MODE_PRIVATE)

    fun notifiedKeys(): Set<String> =
        preferences.getStringSet(KEY_NOTIFIED, emptySet())?.toSet().orEmpty()

    fun saveNotifiedKeys(keys: Set<String>) {
        preferences.edit().putStringSet(KEY_NOTIFIED, keys.toSet()).apply()
    }

    fun clear() {
        preferences.edit().remove(KEY_NOTIFIED).apply()
    }

    private companion object {
        const val KEY_NOTIFIED = "notified_keys"
    }
}
