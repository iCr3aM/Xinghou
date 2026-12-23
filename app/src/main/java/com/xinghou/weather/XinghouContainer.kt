package com.xinghou.weather

import android.content.Context
import com.xinghou.core.data.UserPreferences
import com.xinghou.core.data.XinghouData
import com.xinghou.core.domain.repository.KnowledgeRepository
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository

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

        override fun loadTemperatureUnit(): String? = preferences.getString(KEY_TEMPERATURE_UNIT, null)
        override fun saveTemperatureUnit(unit: String) {
            preferences.edit().putString(KEY_TEMPERATURE_UNIT, unit).apply()
        }
    }
    private val data = XinghouData(appContext, userPreferences)

    val weatherRepository: WeatherRepository = data.weatherRepository
    val knowledgeRepository: KnowledgeRepository = data.knowledgeRepository
    val settingsRepository: SettingsRepository = data.settingsRepository

    private companion object {
        const val KEY_SELECTED_BODY = "selected_body_id"
        const val KEY_TEMPERATURE_UNIT = "temperature_unit"
    }
}
