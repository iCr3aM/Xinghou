package com.xinghou.core.domain.alerts

import com.xinghou.core.model.AlertInput
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.WeatherAlert
import java.time.Instant
import java.time.ZoneId

/**
 * 星候预警规则引擎（纯函数，无外部依赖）。
 * 相同天体、相同本地日期、相同规则只产出一条预警；输出稳定的 id / dedupeKey。
 */
object AlertEngine {

    fun generate(input: AlertInput, nowMillis: Long): List<WeatherAlert> {
        val zone = ZoneId.systemDefault()
        val localDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toString()
        val out = mutableListOf<WeatherAlert>()

        fun add(
            rule: String,
            title: String,
            severity: AlertSeverity,
            body: String,
            action: String?,
            onsetHours: Int? = null,
            durationHours: Int? = null,
            probability: Int? = null,
        ) {
            val key = "${input.bodyId}:$rule:$localDate"
            val from = onsetHours?.let { nowMillis + it * 3_600_000L }
            val until = durationHours?.let { nowMillis + it * 3_600_000L }
            out += WeatherAlert(
                id = "$key:${severity.name}",
                dedupeKey = key,
                title = title,
                severity = severity,
                updatedAtMillis = nowMillis,
                validFromMillis = from,
                expiresAtMillis = until,
                onsetText = onsetHours?.let { "预计 $it 小时后影响" },
                probabilityPct = probability,
                body = body,
                action = action,
                source = "星候预警",
            )
        }

        val parent = input.parentBodyId
        val bodyId = input.bodyId
        // 火星：沙尘与严寒
        if (parent == "mars" || bodyId.startsWith("mars_")) {
            val tau = input.dustTau ?: 0.0
            val dust = input.dustLevel ?: 0f
            when {
                tau >= 3.0 || dust >= 0.85f -> add(
                    rule = "mars_dust_storm",
                    title = "沙尘暴橙色预警",
                    severity = AlertSeverity.WARN,
                    body = "沙尘浓度持续升高，能见度可能降至约 ${visibilityText(input.visibilityKm ?: 5.0)} 以下，出行请避开开阔地带。",
                    action = "减少外出，注意护目与呼吸防护",
                    onsetHours = 2,
                    durationHours = 8,
                    probability = 80,
                )
                tau >= 1.2 || dust >= 0.5f -> add(
                    rule = "mars_dust",
                    title = "扬尘黄色预警",
                    severity = AlertSeverity.NOTICE,
                    body = "局地扬尘增多，远处地平线逐渐模糊，能见度约 ${visibilityText(input.visibilityKm ?: 20.0)}。",
                    action = "外出佩戴口罩，留意能见度变化",
                    onsetHours = 1,
                    durationHours = 6,
                    probability = 65,
                )
            }
            if (input.lowC <= -80) {
                add(
                    rule = "mars_severe_cold",
                    title = "严寒黄色预警",
                    severity = AlertSeverity.NOTICE,
                    body = "夜间最低气温约 ${input.lowC}°，长时间停留在户外需注意保暖。",
                    action = "添衣保暖，缩短夜间停留",
                    onsetHours = 1,
                    durationHours = 10,
                    probability = 70,
                )
            }
        }

        // 地球：常见气象语义
        if (parent == "earth" || bodyId.startsWith("earth_")) {
            val precip = input.precipProbabilityPct ?: 0
            val wind = input.wind
            if (precip >= 60) {
                val snowy = input.highC <= 0
                add(
                    rule = "earth_precip",
                    title = if (snowy) "雨雪黄色预警" else "强降水黄色预警",
                    severity = AlertSeverity.NOTICE,
                    body = if (snowy) "预计有持续降雪，路面可能湿滑，能见度下降。"
                    else "预计短时降水集中，低洼路段可能积水。",
                    action = if (snowy) "注意防滑，减少夜间外出" else "携带雨具，避开低洼路段",
                    onsetHours = 1,
                    durationHours = 6,
                    probability = precip,
                )
            }
            if (input.lowC <= 0) {
                add(
                    rule = "earth_cold",
                    title = "寒冷黄色预警",
                    severity = AlertSeverity.NOTICE,
                    body = "最低气温将降至 ${input.lowC}°，早晚体感偏冷。",
                    action = "添衣保暖，减少夜间外出",
                    onsetHours = 3,
                    durationHours = 12,
                    probability = 75,
                )
            }
            if (input.highC >= 35) {
                add(
                    rule = "earth_heat",
                    title = "高温橙色预警",
                    severity = AlertSeverity.WARN,
                    body = "最高气温将升至 ${input.highC}°，午后体感炎热。",
                    action = "避开正午时段，及时补水",
                    onsetHours = 2,
                    durationHours = 8,
                    probability = 80,
                )
            }
            if (wind != null && wind.unit == com.xinghou.core.model.WindUnit.MPS && wind.speed >= 10.8) {
                add(
                    rule = "earth_wind",
                    title = "大风蓝色预警",
                    severity = AlertSeverity.INFO,
                    body = "平均风力增强至 ${String.format(java.util.Locale.US, "%.1f", wind.speed)} m/s，高空坠物风险增加。",
                    action = "收好阳台物品，远离临时搭建物",
                    onsetHours = 1,
                    durationHours = 6,
                    probability = 70,
                )
            }
        }

        // 金星：硫酸云与高压
        if (parent == "venus" || bodyId.startsWith("venus_")) {
            add(
                rule = "venus_cloud",
                title = "硫酸云黄色预警",
                severity = AlertSeverity.NOTICE,
                body = "云层遮挡持续，能见度约 ${visibilityText(input.visibilityKm ?: 2.0)}，气压维持高位。",
                action = "留在掩体内，检查防护服密封",
                onsetHours = null,
                durationHours = 24,
                probability = null,
            )
        }

        // 土卫六：甲烷雨
        if (bodyId == "titan" || bodyId.startsWith("titan_")) {
            val precip = input.precipProbabilityPct ?: 0
            if (precip >= 45) {
                add(
                    rule = "titan_methane_rain",
                    title = "甲烷雨提醒",
                    severity = AlertSeverity.NOTICE,
                    body = "低洼湖岸湿滑，甲烷雨可能持续一段时间。",
                    action = "放慢步幅，避开积水湖岸",
                    onsetHours = 1,
                    durationHours = 5,
                    probability = precip,
                )
            }
        }

        // 巨行星：强风
        if (parent == "jupiter" || parent == "saturn" || parent == "uranus" || parent == "neptune") {
            val wind = input.wind
            if (wind != null && wind.unit == com.xinghou.core.model.WindUnit.MPS && wind.speed >= 30.0) {
                add(
                    rule = "giant_wind",
                    title = "强风黄色预警",
                    severity = AlertSeverity.NOTICE,
                    body = "云顶风速约 ${String.format(java.util.Locale.US, "%.0f", wind.speed)} m/s，浮空平台需注意固定。",
                    action = "留在舱内，收好移动物品",
                    onsetHours = 1,
                    durationHours = 12,
                    probability = 65,
                )
            }
        }

        // 特殊对象：概率 / 活动类提醒
        val prob = input.probabilityPct ?: input.precipProbabilityPct ?: 0
        when {
            bodyId.startsWith("sgr_") && prob >= 40 -> add(
                rule = "magnetar_burst",
                title = "磁暴橙色预警",
                severity = AlertSeverity.WARN,
                body = "磁层活动增强，未来数小时暴发概率约 $prob%，高能辐射可能波动。",
                action = "留在屏蔽区，暂停室外活动",
                onsetHours = 1,
                durationHours = 6,
                probability = prob,
            )
            bodyId.startsWith("bh_") && prob >= 55 -> add(
                rule = "black_hole_flare",
                title = "耀发橙色预警",
                severity = AlertSeverity.WARN,
                body = "活动区亮度上升，耀发概率约 $prob%，观测窗口可能短暂变差。",
                action = "远距离观测，避免直视最亮区域",
                onsetHours = 1,
                durationHours = 4,
                probability = prob,
            )
            bodyId.startsWith("quasar_") && prob >= 50 -> add(
                rule = "quasar_active",
                title = "吸积活跃黄色预警",
                severity = AlertSeverity.NOTICE,
                body = "吸积活动偏强，光变幅度增大，观测条件可能起伏。",
                action = "调整观测时间，避开活跃时段",
                onsetHours = 2,
                durationHours = 8,
                probability = prob,
            )
            input.forecastKind == "PROBABILITY" && prob >= 70 -> add(
                rule = "special_activity",
                title = "活动黄色预警",
                severity = AlertSeverity.NOTICE,
                body = "未来数小时活动概率约 $prob%，环境条件可能变化。",
                action = "留意实时观测提示，预留备用行程",
                onsetHours = 1,
                durationHours = 4,
                probability = prob,
            )
        }

        return out.distinctBy { it.dedupeKey }
    }

    private fun visibilityText(km: Double): String = when {
        km >= 10 -> "${(km / 5).toInt() * 5} km"
        km >= 1 -> String.format(java.util.Locale.US, "%.1f km", km)
        else -> "${(km * 1000).toInt()} m"
    }
}
