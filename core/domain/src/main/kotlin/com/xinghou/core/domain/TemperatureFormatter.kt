package com.xinghou.core.domain

object TemperatureFormatter {
    /**
     * 统一使用数学负号 U+2212，避免与连字符混淆；正温度不带加号。
     */
    fun formatCelsius(value: Int): String = if (value < 0) "−${-value}°" else "$value°"
}