package com.xinghou.weather

import android.content.Context
import com.xinghou.core.data.SelectedBodyStorage
import com.xinghou.core.data.XinghouData
import com.xinghou.core.domain.repository.KnowledgeRepository
import com.xinghou.core.domain.repository.WeatherRepository

/**
 * 手动依赖装配入口。feature 只拿 domain 接口；正式开发如引入 Hilt，
 * 可把这里的属性替换成 @Provides，不影响页面和仓库实现。
 */
class XinghouContainer(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("xinghou_state", Context.MODE_PRIVATE)
    private val storage = object : SelectedBodyStorage {
        override fun load(): String? = preferences.getString(KEY_SELECTED_BODY, null)
        override fun save(bodyId: String) {
            preferences.edit().putString(KEY_SELECTED_BODY, bodyId).apply()
        }
    }
    private val data = XinghouData(appContext, storage)

    val weatherRepository: WeatherRepository = data.weatherRepository
    val knowledgeRepository: KnowledgeRepository = data.knowledgeRepository

    private companion object {
        const val KEY_SELECTED_BODY = "selected_body_id"
    }
}
