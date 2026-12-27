package com.xinghou.weather

import android.content.Context
import com.xinghou.core.data.UserPreferences
import com.xinghou.core.data.XinghouData
import com.xinghou.core.domain.destinations.RecommendationSession
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 手动依赖装配入口。feature 只拿 domain 接口；正式开发如引入 Hilt，
 * 可把这里的属性替换成 @Provides，不影响页面和仓库实现。
 */
class XinghouContainer(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("xinghou_state", Context.MODE_PRIVATE)
    private val userPreferences = object : UserPreferences {
        override fun loadSelectedBody(): String? = preferences.getString(KEY_SELECTED_BODY, null)
        override fun saveSelectedBody(bodyId: String) {
            preferences.edit().putString(KEY_SELECTED_BODY, bodyId).apply()
        }

        override fun loadSavedBodies(): List<String>? =
            preferences.getString(KEY_SAVED_BODIES, null)
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }

        override fun saveSavedBodies(bodyIds: List<String>) {
            preferences.edit().putString(KEY_SAVED_BODIES, bodyIds.joinToString(",")).apply()
        }

        override fun loadTemperatureUnit(): String? = preferences.getString(KEY_TEMPERATURE_UNIT, null)
        override fun saveTemperatureUnit(unit: String) {
            preferences.edit().putString(KEY_TEMPERATURE_UNIT, unit).apply()
        }

        override fun loadAlertRemindersEnabled(): Boolean =
            preferences.getBoolean(KEY_ALERT_REMINDERS_ENABLED, false)

        override fun saveAlertRemindersEnabled(enabled: Boolean) {
            preferences.edit().putBoolean(KEY_ALERT_REMINDERS_ENABLED, enabled).apply()
        }
    }
    private val data = XinghouData(appContext, userPreferences)

    val weatherRepository: WeatherRepository = data.weatherRepository
    val settingsRepository: SettingsRepository = data.settingsRepository
    val recommendationSession = RecommendationSession(System.nanoTime())
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private companion object {
        const val KEY_SELECTED_BODY = "selected_body_id"
        const val KEY_SAVED_BODIES = "saved_body_ids"
        const val KEY_TEMPERATURE_UNIT = "temperature_unit"
        const val KEY_ALERT_REMINDERS_ENABLED = "alert_reminders_enabled"
    }
}
