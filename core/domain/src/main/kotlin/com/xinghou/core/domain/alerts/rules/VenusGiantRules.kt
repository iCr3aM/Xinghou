package com.xinghou.core.domain.alerts.rules

import com.xinghou.core.domain.alerts.HazardContext
import com.xinghou.core.domain.alerts.HazardResult
import com.xinghou.core.domain.alerts.HazardRule
import com.xinghou.core.model.AlertCertainty
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind

/** 金星与巨行星：恒定物理环境用「环境提示」，不再每日重复「黄色预警」。 */
object VenusGiantRules : HazardRule {
    override val id = "venus_giant"

    override fun evaluate(ctx: HazardContext): List<HazardResult> {
        val out = mutableListOf<HazardResult>()
        if (ctx.isVenus) {
            out += HazardResult(
                rule = "venus_heat_pressure", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.OBSERVED,
                title = "高温高压环境提示",
                body = "地表温度约 737 K，气压约为地球的 92 倍，热量难以散失。",
                action = "仅在具备防护条件的区域内活动。",
                persistent = true,
            )
            out += HazardResult(
                rule = "venus_sulfuric_cloud", kind = HazardKind.RISK, category = HazardCategory.ATMOSPHERE,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.OBSERVED,
                title = "硫酸云环境提示",
                body = "硫酸云层长期覆盖，能见度低，气溶胶具有腐蚀性。",
                action = "减少露天停留，做好防护。",
                persistent = true,
            )
            return out
        }
        if (!ctx.isGiant) return emptyList()
        val speed = ctx.windSpeedMps
        if (speed != null && speed >= 30.0) {
            val severity = if (speed >= 100.0) AlertSeverity.WARN else AlertSeverity.NOTICE
            val body = if (speed >= 100.0) {
                "高空风速约 ${String.format(java.util.Locale.US, "%.0f", speed)} m/s，云层流动迅猛。"
            } else {
                "高空风速约 ${String.format(java.util.Locale.US, "%.1f", speed)} m/s，风场持续偏强。"
            }
            out += HazardResult(
                rule = "giant_wind", kind = HazardKind.RISK, category = HazardCategory.WIND,
                severity = severity, certainty = AlertCertainty.OBSERVED,
                title = "强风环境提示",
                body = body,
                action = "安排活动时避开强风带，固定随身物品。",
                persistent = true,
            )
        }
        return out
    }
}
