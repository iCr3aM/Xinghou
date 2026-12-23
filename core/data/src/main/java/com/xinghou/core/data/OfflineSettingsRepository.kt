package com.xinghou.core.data

import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** 本地设置仓库：温度单位持久化到 SharedPreferences，重启后保持。 */
class OfflineSettingsRepository(
    private val preferences: UserPreferences?,
) : SettingsRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val unitFlow = MutableStateFlow(
        runCatching { TemperatureUnit.valueOf(preferences?.loadTemperatureUnit().orEmpty()) }
            .getOrDefault(TemperatureUnit.CELSIUS),
    )

    override fun observeTemperatureUnit(): Flow<TemperatureUnit> = unitFlow

    override suspend fun setTemperatureUnit(unit: TemperatureUnit) {
        unitFlow.value = unit
        scope.launch { preferences?.saveTemperatureUnit(unit.name) }
    }
}
