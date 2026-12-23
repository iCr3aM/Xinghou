package com.xinghou.core.model

/** 温度显示单位；仅 °C 与 °F 两档，点击主温度即可切换。 */
enum class TemperatureUnit {
    CELSIUS,
    FAHRENHEIT,
    ;

    fun toggled(): TemperatureUnit = if (this == CELSIUS) FAHRENHEIT else CELSIUS
}
