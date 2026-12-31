package com.xinghou.core.domain.repository

import com.xinghou.core.model.CelestialBody
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf

interface WeatherRepository {
    fun observeBodies(): Flow<List<CelestialBody>>
    fun observeSelectedBody(): Flow<CelestialBody?>
    fun observeSavedBodyIds(): Flow<List<String>>

    /** 首屏数据就绪信号：离线仓库在目录加载并发布选中目的地后置 true；默认实现始终就绪。 */
    fun observeReady(): Flow<Boolean> = flowOf(true)
    suspend fun selectBody(bodyId: String)
    suspend fun addSavedBody(bodyId: String)
    suspend fun removeSavedBody(bodyId: String)
    suspend fun resetSavedBodies()

    /** 供搜索预览按需计算单个目的地的当前天气；默认不提供。 */
    fun computeBodyWeather(bodyId: String, epochMillis: Long): CelestialBody? = null

    /** 供后台预警检查与桌面小组件读取当前已添加目的地的离线计算结果。 */
    suspend fun snapshotSavedBodies(epochMillis: Long): List<CelestialBody> {
        val ids = observeSavedBodyIds().first()
        val byId = observeBodies().first().associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    /** 供桌面小组件读取当前选中目的地的最新离线计算结果。 */
    suspend fun snapshotSelectedBody(epochMillis: Long): CelestialBody? =
        observeSelectedBody().first()

    /**
     * 仅地球数据源需要实现联网刷新；非地球离线数据返回 Result.success(Unit)。
     * 正式版本应通过自有 BFF 代理，不把任何第三方 Key 放进 APK。
     */
    suspend fun refreshEarth(): Result<Unit>
}
