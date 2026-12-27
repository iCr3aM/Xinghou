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
        val diurnalEmitted = when {
            rangeK >= 110.0 -> {
                out += HazardResult(
                    rule = "airless_diurnal", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                    severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                    title = "极端昼夜温差风险",
                    body = "昼面最高约 ${ctx.highC}°，夜面最低约 ${ctx.lowC}°，温差约 ${rangeK.toInt()} K。",
                    action = "昼面遮阳、夜面防寒，随身增减衣物。",
                    onsetHours = 2, durationHours = 12, ongoing = true,
                    longTerm = true,
                )
                true
            }
            rangeK >= 60.0 -> {
                out += HazardResult(
                    rule = "airless_diurnal", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                    severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                    title = "昼夜温差风险",
                    body = "昼夜温差约 ${rangeK.toInt()} K，昼面与夜面体感差异明显。",
                    action = "随身增减衣物，注意夜面保暖。",
                    onsetHours = 2, durationHours = 12, ongoing = true,
                    longTerm = true,
                )
                true
            }
            else -> false
        }
        // 无大气天体的一昼夜极长（月球约 29.5 个地球日），昼面/夜面持续受热或散热；
        // 已由温差风险覆盖时不再重复叠加高温/严寒提示，避免同一热环境重复预警。
        if (!diurnalEmitted && ctx.highC >= 100) {
            out += HazardResult(
                rule = "airless_heat", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "昼面高温风险",
                body = "昼面最高约 ${ctx.highC}°，日照持续，地表受热明显。",
                action = "减少昼面露天停留，做好遮阳防护。",
                onsetHours = 1, durationHours = 8, ongoing = true,
                longTerm = ctx.persistsAbove(ctx.forecastHighsC, 100),
            )
        }
        if (!diurnalEmitted && ctx.lowC <= -100) {
            out += HazardResult(
                rule = "airless_cold", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "夜面严寒风险",
                body = "夜面最低约 ${ctx.lowC}°，持续散热，长时间停留在户外需注意防寒。",
                action = "缩短夜面停留，做好防寒保暖。",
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
