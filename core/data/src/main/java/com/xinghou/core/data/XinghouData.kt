package com.xinghou.core.data

import android.content.Context
import com.xinghou.core.domain.repository.KnowledgeRepository
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import kotlinx.serialization.json.Json

/**
 * 数据层的唯一装配入口。
 * App 层持有本对象，feature 层只依赖 domain 接口，后续替换网络实现时无需改 UI。
 */
class XinghouData(
    context: Context,
    preferences: UserPreferences? = null,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    val weatherRepository: WeatherRepository = OfflineWeatherRepository(
        context = context,
        json = json,
        preferences = preferences,
    )
    val knowledgeRepository: KnowledgeRepository = OfflineKnowledgeRepository(context, json)
    val settingsRepository: SettingsRepository = OfflineSettingsRepository(preferences)
}
