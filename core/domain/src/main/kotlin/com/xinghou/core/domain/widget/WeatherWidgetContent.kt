package com.xinghou.core.domain.widget

import com.xinghou.core.domain.alerts.AlertReminderPolicy
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit

/** 桌面小组件展示内容：全部由当前选中目的地与显示单位离线派生。 */
data class WeatherWidgetContent(
    val bodyId: String,
    val title: String,
    val condition: String,
    val temperature: String,
    val high: String,
    val low: String,
    val pillText: String,
    val alertTitle: String?,
    val updatedAtMillis: Long,
)

object WeatherWidgetContentFactory {
    fun from(
        body: CelestialBody,
        unit: TemperatureUnit,
        nowMillis: Long,
    ): WeatherWidgetContent {
        val active = AlertReminderPolicy.activeAlerts(body.alerts, nowMillis)
        val topAlert = active.maxByOrNull { it.severity.ordinal }
        return WeatherWidgetContent(
            bodyId = body.id,
            title = body.displayTitle,
            condition = body.condition,
            temperature = TemperatureFormatter.formatBody(body, unit, compact = true),
            high = TemperatureFormatter.formatBodyHigh(body, unit, compact = true),
            low = TemperatureFormatter.formatBodyLow(body, unit, compact = true),
            pillText = body.environmentPill.text,
            alertTitle = topAlert?.title,
            updatedAtMillis = nowMillis,
        )
    }
}

enum class WeatherWidgetLayout {
    SMALL,
    WIDE,
}

data class WeatherWidgetLayoutSpec(
    val layout: WeatherWidgetLayout,
    /** 仅宽卡片展示预警/环境提示第三行，2×2 保持极简三要素。 */
    val showDetailLine: Boolean,
)

object WeatherWidgetLayoutPolicy {
    const val WIDE_MIN_WIDTH_DP = 200f

    fun resolve(widthDp: Float): WeatherWidgetLayoutSpec {
        val layout = if (widthDp >= WIDE_MIN_WIDTH_DP) WeatherWidgetLayout.WIDE else WeatherWidgetLayout.SMALL
        return WeatherWidgetLayoutSpec(layout = layout, showDetailLine = layout == WeatherWidgetLayout.WIDE)
    }
}
