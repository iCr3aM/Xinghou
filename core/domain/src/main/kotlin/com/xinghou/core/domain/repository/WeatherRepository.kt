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

    /**
     * 仅地球数据源需要实现联网刷新；非地球离线数据返回 Result.success(Unit)。
     * 正式版本应通过自有 BFF 代理，不把任何第三方 Key 放进 APK。
     */
    suspend fun refreshEarth(): Result<Unit>
}
