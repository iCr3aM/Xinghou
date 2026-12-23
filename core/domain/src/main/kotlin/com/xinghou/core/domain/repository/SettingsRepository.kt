package com.xinghou.core.domain.repository

import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.flow.Flow

/** 本地显示设置：当前仅温度单位（°C / °F）。时间始终读取设备时间，不提供设置。 */
interface SettingsRepository {
    fun observeTemperatureUnit(): Flow<TemperatureUnit>
    suspend fun setTemperatureUnit(unit: TemperatureUnit)
}
