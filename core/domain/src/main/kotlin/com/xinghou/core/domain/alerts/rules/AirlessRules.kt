package com.xinghou.core.domain.alerts.rules

import com.xinghou.core.domain.alerts.HazardContext
import com.xinghou.core.domain.alerts.HazardResult
import com.xinghou.core.domain.alerts.HazardRule
import com.xinghou.core.domain.alerts.persistsAbove
import com.xinghou.core.domain.alerts.persistsBelow
import com.xinghou.core.model.AlertCertainty
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind

/** 月球 / 水星 / 太阳：无大气或极端热环境，不套用地球气象预警。 */
object AirlessRules : HazardRule {
    override val id = "airless"

    override fun evaluate(ctx: HazardContext): List<HazardResult> {
        val out = mutableListOf<HazardResult>()
        if (ctx.isSun) {
            out += HazardResult(
                rule = "sun_radiation", kind = HazardKind.RISK, category = HazardCategory.RADIATION,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.OBSERVED,
                title = "高能辐射环境提示",
                body = "光球与日冕高能辐射强烈，温度与活动随太阳活动区变化。",
                action = "仅在具备防护条件的观测环境内活动。",
                persistent = true,
            )
            return out
        }
        if (!ctx.isMoon && !ctx.isMercury) return emptyList()

        val rangeK = ctx.diurnalRangeK ?: ctx.thermalRangeC.toDouble()
        if (rangeK >= 110.0) {
            out += HazardResult(
                rule = "airless_diurnal", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "极端昼夜温差风险",
                body = "昼间最高约 ${ctx.highC}°，夜间最低约 ${ctx.lowC}°，温差约 ${rangeK.toInt()} K。",
                action = "昼间遮阳、夜间防寒，随身增减衣物。",
                onsetHours = 2, durationHours = 12, ongoing = true,
                longTerm = true,
            )
        } else if (rangeK >= 60.0) {
            out += HazardResult(
                rule = "airless_diurnal", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                title = "昼夜温差风险",
                body = "昼夜温差约 ${rangeK.toInt()} K，昼间与夜间体感差异明显。",
                action = "随身增减衣物，注意夜间保暖。",
                onsetHours = 2, durationHours = 12, ongoing = true,
                longTerm = true,
            )
        }
        if (ctx.highC >= 100) {
            out += HazardResult(
                rule = "airless_heat", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "昼间高温风险",
                body = "昼间最高约 ${ctx.highC}°，地表受日光直射升温明显。",
                action = "避开正午时段的露天活动。",
                onsetHours = 1, durationHours = 8, ongoing = true,
                longTerm = ctx.persistsAbove(ctx.forecastHighsC, 100),
            )
        }
        if (ctx.lowC <= -100) {
            out += HazardResult(
                rule = "airless_cold", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "夜间严寒风险",
                body = "夜间最低约 ${ctx.lowC}°，长时间停留在户外需注意防寒。",
                action = "添衣保暖，缩短夜间停留。",
                onsetHours = 1, durationHours = 10, ongoing = true,
                longTerm = ctx.persistsBelow(ctx.forecastLowsC, -100),
            )
        }

        val radiation = ctx.radiationLevel.orEmpty()
        if (radiation.contains("强")) {
            out += HazardResult(
                rule = "airless_radiation", kind = HazardKind.RISK, category = HazardCategory.RADIATION,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.OBSERVED,
                title = "强辐射风险",
                body = "缺少大气遮挡，辐射水平偏高，露天活动需注意防护。",
                action = "减少露天停留，做好辐射防护。",
                persistent = true,
            )
        }
        out += HazardResult(
            rule = "airless_vacuum", kind = HazardKind.RISK, category = HazardCategory.ENVIRONMENT,
            severity = AlertSeverity.NOTICE, certainty = AlertCertainty.OBSERVED,
            title = "无大气环境提示",
            body = "地表接近真空，无风、无降水，昼夜温差由日照直接决定。",
            action = "仅在具备防护条件的区域内活动。",
            persistent = true,
        )
        return out
    }
}
