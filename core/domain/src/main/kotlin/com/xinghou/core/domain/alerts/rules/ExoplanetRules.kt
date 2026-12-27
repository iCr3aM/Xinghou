package com.xinghou.core.domain.alerts.rules

import com.xinghou.core.domain.alerts.HazardContext
import com.xinghou.core.domain.alerts.HazardResult
import com.xinghou.core.domain.alerts.HazardRule
import com.xinghou.core.model.AlertCertainty
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind

/** 系外行星与特殊行星：极端温度、铁雨/玻璃雨、岩浆活动。 */
object ExoplanetRules : HazardRule {
    override val id = "exoplanet"

    override fun evaluate(ctx: HazardContext): List<HazardResult> {
        if (!ctx.isExoplanet) return emptyList()
        val out = mutableListOf<HazardResult>()
        if (ctx.condition.contains("铁雨")) {
            out += HazardResult(
                rule = "exo_iron_rain", kind = HazardKind.RISK, category = HazardCategory.ATMOSPHERE,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "铁雨风险",
                body = "晨昏线附近可能出现液态铁雨，云顶环境极端。",
                action = "避开晨昏线附近区域，留意天气变化。",
                onsetHours = 2, durationHours = 8, ongoing = true,
            )
        }
        if (ctx.condition.contains("玻璃雨")) {
            out += HazardResult(
                rule = "exo_glass_rain", kind = HazardKind.RISK, category = HazardCategory.ATMOSPHERE,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.POSSIBLE,
                title = "玻璃雨风险",
                body = "云层反射强烈，晨昏线附近可能出现硅酸盐玻璃雨。",
                action = "避开晨昏线附近区域，做好防护。",
                onsetHours = 2, durationHours = 8, ongoing = true,
            )
        }
        if (ctx.condition.contains("岩雨")) {
            out += HazardResult(
                rule = "exo_rock_rain", kind = HazardKind.RISK, category = HazardCategory.ATMOSPHERE,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "岩雨风险",
                body = "昼侧蒸发岩质在冷凝后形成岩雨，伴随超音速风与强热辐射。",
                action = "避开岩雨时段与低洼地形，留在稳固遮蔽处。",
                onsetHours = 2, durationHours = 6, ongoing = true,
            )
        }
        if (ctx.condition.contains("岩浆") || ctx.condition.contains("火山云")) {
            out += HazardResult(
                rule = "exo_lava", kind = HazardKind.RISK, category = HazardCategory.ACTIVITY,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "岩浆活动风险",
                body = "岩浆海与火山云活动持续，热辐射强烈，地表环境变化快。",
                action = "远离熔岩区域，留意高温热辐射。",
                onsetHours = 1, durationHours = 12, ongoing = true,
            )
        }
        val extremeK = ctx.extremeTemperatureK
        val veryHot = ctx.highC >= 200 || (extremeK != null && extremeK >= 800.0)
        if (veryHot) {
            val tempText = when {
                extremeK != null && extremeK >= 1.0e5 -> "昼侧温度达到极端高能水平"
                ctx.highC >= 200 -> "昼侧最高约 ${ctx.highC}°"
                else -> "昼侧温度极高"
            }
            out += HazardResult(
                rule = "exo_hot", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.OBSERVED,
                title = "极端高温环境提示",
                body = "$tempText，热辐射强烈，云层与大气流动剧烈。",
                action = "仅在具备防护条件的区域内活动。",
                persistent = true,
            )
        }
        val veryCold = ctx.lowC <= -120 || (extremeK != null && extremeK < 60.0)
        if (veryCold) {
            out += HazardResult(
                rule = "exo_cold", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.OBSERVED,
                title = "极端低温环境提示",
                body = "夜侧或整体温度极低，露天停留体感严寒。",
                action = "做好防寒保暖，缩短露天停留。",
                persistent = true,
            )
        }
        return out
    }
}
