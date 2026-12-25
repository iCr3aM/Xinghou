package com.xinghou.core.domain.repository

import com.xinghou.core.model.CelestialBody
import kotlinx.coroutines.flow.Flow

interface WeatherRepository {
    fun observeBodies(): Flow<List<CelestialBody>>
    fun observeSelectedBody(): Flow<CelestialBody?>
    fun observeSavedBodyIds(): Flow<List<String>>
    suspend fun selectBody(bodyId: String)
    suspend fun addSavedBody(bodyId: String)
    suspend fun removeSavedBody(bodyId: String)
    suspend fun resetSavedBodies()

    /** 供搜索预览按需计算单个目的地的当前天气；默认不提供。 */
    fun computeBodyWeather(bodyId: String, epochMillis: Long): CelestialBody? = null

    /**
     * 仅地球数据源需要实现联网刷新；非地球离线数据返回 Result.success(Unit)。
     * 正式版本应通过自有 BFF 代理，不把任何第三方 Key 放进 APK。
     */
    suspend fun refreshEarth(): Result<Unit>
}
