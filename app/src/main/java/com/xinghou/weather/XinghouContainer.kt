package com.xinghou.weather

import android.content.Context
import com.xinghou.core.data.XinghouData
import com.xinghou.core.domain.repository.KnowledgeRepository
import com.xinghou.core.domain.repository.WeatherRepository

/**
 * 手动依赖装配入口。feature 只拿 domain 接口；正式开发如引入 Hilt，
 * 可把这里的属性替换成 @Provides，不影响页面和仓库实现。
 */
class XinghouContainer(context: Context) {
    private val data = XinghouData(context.applicationContext)

    val weatherRepository: WeatherRepository = data.weatherRepository
    val knowledgeRepository: KnowledgeRepository = data.knowledgeRepository
}