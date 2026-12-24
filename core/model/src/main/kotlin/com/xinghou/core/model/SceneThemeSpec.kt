package com.xinghou.core.model

/**
 * 场景主题规格：由核心推导层按天体的场景色、昼夜因子与尘量输出纯数据，
 * 界面层只负责把 ARGB 映射为语义色，不反向依赖业务模块。
 */
data class SceneThemeSpec(
    val skyTopArgb: Long,
    val skyMidArgb: Long,
    val skyBottomArgb: Long,
    val bodyAccentArgb: Long,
    val accentStartArgb: Long = bodyAccentArgb,
    val accentMidArgb: Long = bodyAccentArgb,
    val accentEndArgb: Long = bodyAccentArgb,
    val surfaceTintArgb: Long = 0xFF0E1117,
    val daylight: Float = 1f,
    val twilight: Float = 0f,
    val dustLevel: Float = 0f,
    val isAirless: Boolean = false,
    val isTidallyLocked: Boolean = false,
    val sceneParams: Map<String, Float> = emptyMap(),
)

data class LightingState(
    val solarElevationDeg: Double,
    val daylight: Float,
    val twilight: Float,
    val dustLevel: Float,
    val condition: String,
)
