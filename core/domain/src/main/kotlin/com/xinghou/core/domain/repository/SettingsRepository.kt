package com.xinghou.core.domain.repository

import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.flow.Flow

/** 本地显示设置：温度单位支持 °C / °F / K；预警提醒仅在主动开启后本地生效。 */
interface SettingsRepository {
    fun observeTemperatureUnit(): Flow<TemperatureUnit>
    suspend fun setTemperatureUnit(unit: TemperatureUnit)

    fun observeAlertRemindersEnabled(): Flow<Boolean>
    suspend fun setAlertRemindersEnabled(enabled: Boolean)

    /** 后台检查在离线调度中同步读取开关状态，未开启时直接跳过。 */
    fun alertRemindersEnabledNow(): Boolean = false
}
