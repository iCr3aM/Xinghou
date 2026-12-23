package com.xinghou.core.model

/** 温度显示单位：摄氏度、华氏度、开尔文，点击主温度依次切换。 */
enum class TemperatureUnit {
    CELSIUS,
    FAHRENHEIT,
    KELVIN,
    ;

    fun toggled(): TemperatureUnit = when (this) {
        CELSIUS -> FAHRENHEIT
        FAHRENHEIT -> KELVIN
        KELVIN -> CELSIUS
    }
}
