package com.xinghou.core.domain.alerts.rules

import com.xinghou.core.domain.alerts.HazardContext
import com.xinghou.core.domain.alerts.HazardResult
import com.xinghou.core.domain.alerts.HazardRule
import com.xinghou.core.model.AlertCertainty
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind

/** 土卫六：甲烷雨、橙色霾、严寒、长夜。 */
object TitanRules : HazardRule {
    override val id = "titan"

    override fun evaluate(ctx: HazardContext): List<HazardResult> {
        if (!ctx.isTitan) return emptyList()
        val out = mutableListOf<HazardResult>()
        val raining = ctx.condition.contains("甲烷雨")
        if (raining) {
            out += HazardResult(
                rule = "titan_methane_rain", kind = HazardKind.RISK, category = HazardCategory.ATMOSPHERE,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                title = "甲烷雨风险",
                body = "低洼湖岸湿滑，甲烷雨可能持续一段时间，低洼路段注意积水与路滑。",
                action = "放慢步幅，避开湖岸与低洼积水区。",
                onsetHours = 1, durationHours = 5, ongoing = true,
            )
        }
        if (ctx.condition.contains("霾")) {
            out += HazardResult(
                rule = "titan_haze", kind = HazardKind.RISK, category = HazardCategory.ATMOSPHERE,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.OBSERVED,
                title = "橙色霾风险",
                body = "橙色霾层浓重，能见度下降，远处地平线模糊。",
                action = "沿步道行走，携带照明并放慢速度。",
                onsetHours = 1, durationHours = 8, ongoing = true,
            )
        }
        val extremeK = ctx.extremeTemperatureK
        if (extremeK != null && extremeK in 1.0..120.0) {
            out += HazardResult(
                rule = "titan_cold", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.OBSERVED,
                title = "严寒环境提示",
                body = "地表约 94 K，长期处于严寒环境，户外停留体感很低。",
                action = "做好防寒保暖，缩短露天停留。",
                persistent = true,
            )
        }
        out += HazardResult(
            rule = "titan_long_day", kind = HazardKind.RISK, category = HazardCategory.ORBITAL,
            severity = AlertSeverity.INFO, certainty = AlertCertainty.OBSERVED,
            title = "长夜环境提示",
            body = "一昼夜约 16 个地球日，昼长与夜长变化缓慢。",
            action = "按钟点安排作息与照明。",
            persistent = true,
        )
        return out
    }
}
