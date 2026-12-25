package com.xinghou.core.domain.climate

import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.WeatherAlert

/** 已校准概率过滤：仅 calibrated 为 true 且原值非空时返回 0..100 限幅值。 */
fun calibratedProbability(percent: Int?, calibrated: Boolean): Int? {
    if (!calibrated || percent == null) return null
    return percent.coerceIn(0, 100)
}

fun forecastProbability(day: ForecastDay): Int? =
    calibratedProbability(day.probability, day.probabilityCalibrated)

fun hourlyProbability(point: HourlyPoint): Int? =
    calibratedProbability(point.probability, point.probabilityCalibrated)

fun alertProbability(alert: WeatherAlert): Int? =
    calibratedProbability(alert.probabilityPct, alert.probabilityCalibrated)

/** 仪表活动概率：先取非持续类提示中首个已校准值，再取预报中首个已校准值；均无时为 null。 */
fun instrumentProbability(alerts: List<WeatherAlert>, forecast: List<ForecastDay>): Int? {
    alerts.forEach { alert ->
        if (!alert.persistent) {
            alertProbability(alert)?.let { return it }
        }
    }
    forecast.forEach { day ->
        forecastProbability(day)?.let { return it }
    }
    return null
}

/** 已校准概率的展示文案；调用方须先用 calibratedProbability 系列过滤。 */
fun probabilityDisplayText(percent: Int?): String? =
    percent?.coerceIn(0, 100)?.let { "概率 $it%" }
