package com.xinghou.core.domain.alerts.rules

import com.xinghou.core.domain.alerts.HazardContext
import com.xinghou.core.domain.alerts.HazardResult
import com.xinghou.core.domain.alerts.HazardRule
import com.xinghou.core.domain.alerts.formatVisibility
import com.xinghou.core.domain.alerts.persistsBelow
import com.xinghou.core.domain.alerts.raised
import com.xinghou.core.model.AlertCertainty
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind

/** 火星：沙尘、严寒、昼夜温差、强风，沙尘与强风复合升档。 */
object MarsRules : HazardRule {
    override val id = "mars"

    override fun evaluate(ctx: HazardContext): List<HazardResult> {
        if (!ctx.isMars) return emptyList()
        val out = mutableListOf<HazardResult>()
        val tau = ctx.dustTau ?: 0.0
        val dust = ctx.dustLevel ?: 0f
        val wind = ctx.windSpeedMps

        val dustLevel = when {
            tau >= 3.0 || dust >= 1.0f -> AlertSeverity.WARN
            tau >= 1.2 || dust >= 0.6f -> AlertSeverity.NOTICE
            tau >= 0.5 || dust >= 0.3f -> AlertSeverity.INFO
            else -> null
        }
        if (dustLevel != null) {
            val compounded = if (wind != null && wind >= 20.0) dustLevel.raised() else dustLevel
            val title = when (compounded) {
                AlertSeverity.SEVERE, AlertSeverity.WARN -> "强沙尘风险"
                AlertSeverity.NOTICE -> "沙尘风险"
                else -> "扬尘风险"
            }
            val visibility = ctx.visibilityKm?.let { "能见度约 ${formatVisibility(it)}" } ?: "能见度可能下降"
            out += HazardResult(
                rule = "mars_dust", kind = HazardKind.RISK, category = HazardCategory.ATMOSPHERE,
                severity = compounded, certainty = AlertCertainty.OBSERVED,
                title = title,
                body = "沙尘浓度升高，$visibility，出行请避开开阔地带。",
                action = "减少外出，注意护目与呼吸防护。",
                onsetHours = 2, durationHours = 8, ongoing = true,
            )
        }

        when {
            ctx.lowC <= -100 -> out += HazardResult(
                rule = "mars_cold", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "严寒风险",
                body = "夜间最低气温约 ${ctx.lowC}°，长时间停留在户外需注意防寒。",
                action = "添衣保暖，缩短夜间停留。",
                onsetHours = 1, durationHours = 10, ongoing = true,
                longTerm = ctx.persistsBelow(ctx.forecastLowsC, -100),
            )
            ctx.lowC <= -80 -> out += HazardResult(
                rule = "mars_cold", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                title = "严寒风险",
                body = "夜间最低气温约 ${ctx.lowC}°，长时间停留在户外需注意防寒。",
                action = "添衣保暖，缩短夜间停留。",
                onsetHours = 1, durationHours = 10, ongoing = true,
                longTerm = ctx.persistsBelow(ctx.forecastLowsC, -80),
            )
        }

        val rangeK = ctx.diurnalRangeK ?: ctx.thermalRangeC.toDouble()
        when {
            rangeK >= 90.0 -> out += HazardResult(
                rule = "mars_diurnal", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "昼夜温差风险",
                body = "昼夜温差约 ${rangeK.toInt()} K，午后与夜间体感差异很大。",
                action = "随身增减衣物，夜间注意保暖。",
                onsetHours = 2, durationHours = 12, ongoing = true,
                longTerm = true,
            )
            rangeK >= 60.0 -> out += HazardResult(
                rule = "mars_diurnal", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                title = "昼夜温差风险",
                body = "昼夜温差约 ${rangeK.toInt()} K，午后与夜间体感差异明显。",
                action = "随身增减衣物，夜间注意保暖。",
                onsetHours = 2, durationHours = 12, ongoing = true,
                longTerm = true,
            )
        }

        if (wind != null) {
            when {
                wind >= 30.0 -> out += HazardResult(
                    rule = "mars_wind", kind = HazardKind.RISK, category = HazardCategory.WIND,
                    severity = AlertSeverity.WARN, certainty = AlertCertainty.OBSERVED,
                    title = "强风风险",
                    body = "平均风速约 ${String.format(java.util.Locale.US, "%.1f", wind)} m/s，扬尘可能加重。",
                    action = "固定随身物品，避开开阔风口。",
                    onsetHours = 1, durationHours = 8, ongoing = true,
                )
                wind >= 20.0 -> out += HazardResult(
                    rule = "mars_wind", kind = HazardKind.RISK, category = HazardCategory.WIND,
                    severity = AlertSeverity.NOTICE, certainty = AlertCertainty.OBSERVED,
                    title = "强风风险",
                    body = "平均风速约 ${String.format(java.util.Locale.US, "%.1f", wind)} m/s，体感风阻明显。",
                    action = "固定随身物品，避开开阔风口。",
                    onsetHours = 1, durationHours = 8, ongoing = true,
                )
            }
        }
        return out
    }
}
