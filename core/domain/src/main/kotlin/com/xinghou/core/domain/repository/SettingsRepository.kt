package com.xinghou.core.domain.repository

import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.flow.Flow

/** 本地显示设置：温度单位支持 °C / °F / K。时间始终读取设备时间，不提供设置。 */
interface SettingsRepository {
    fun observeTemperatureUnit(): Flow<TemperatureUnit>
    suspend fun setTemperatureUnit(unit: TemperatureUnit)
}
