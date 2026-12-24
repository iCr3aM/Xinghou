package com.xinghou.core.model

/** 离线物理气候模型标识。 */
enum class ClimateModelKind {
    MARS,
    MOON,
    MERCURY,
    VENUS,
    GIANT,
    SUN,
    EARTH,
    DEEP_SEA,
    PLUTO,
    EXOPLANET,
    EQUILIBRIUM,
}

/**
 * 目的地点位气候参数。目录只保存参数，运行时由纯 Kotlin 天文与气候引擎
 * 按当前 UTC 计算当前温度、日高低温、逐时与 15 日序列。
 */
data class ClimateSpec(
    val model: ClimateModelKind,
    val bodyId: String = "",
    val latitudeDeg: Double = 0.0,
    val longitudeEastDeg: Double = 0.0,
    val elevationM: Double = 0.0,
    val tau: Double = 0.42,
    val referenceTempK: Double = 0.0,
    val referencePressureBar: Double = 1.0,
    val reference01BarK: Double = 0.0,
    val latitudeAmpK: Double = 0.0,
    val earthBaseTempC: Double = 0.0,
    val earthBaseHighC: Double = 0.0,
    val earthBaseLowC: Double = 0.0,
    val dayNightAmpK: Double = 1.5,
    val tidallyLocked: Boolean = false,
    val orbitalPeriodDays: Double = 1.0,
    val prevailingWindDeg: Int? = null,
    val windBaseMps: Double? = null,
    val windVariability: Double = 0.25,
    val humidityBasePct: Double? = null,
    val precipBaseProbPct: Double? = null,
    val cloudBasePct: Double? = null,
    val uvBase: Double? = null,
    val pressureBaseHpa: Double? = null,
    val weatherSeed: Int? = null,
)
