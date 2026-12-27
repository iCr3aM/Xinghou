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
import com.xinghou.core.model.WindUnit
import kotlin.math.roundToInt

/** 地球点位：官方样式预警仅在阈值与国标一致时使用，数据不足项降级为风险提示。 */
object EarthRules : HazardRule {
    override val id = "earth"

    override fun evaluate(ctx: HazardContext): List<HazardResult> {
        if (!ctx.isEarth) return emptyList()
        val out = mutableListOf<HazardResult>()

        // 高温：连续三天>=35 黄色；24h 内>=37 橙色；>=40 红色；预报区间持续满足则归为长期风险
        val next3 = ctx.forecastHighsC.take(3)
        when {
            ctx.highC >= 40 -> out += HazardResult(
                rule = "earth_heat", kind = HazardKind.WARNING, category = HazardCategory.THERMAL,
                severity = AlertSeverity.SEVERE, certainty = AlertCertainty.LIKELY,
                title = "高温红色预警",
                body = "今日最高气温 ${ctx.highC}°，午后体感酷热，户外活动需格外注意。",
                action = "避开正午时段，及时补水并减少户外停留。",
                onsetHours = 2, durationHours = 8, ongoing = true,
                longTerm = ctx.persistsAbove(ctx.forecastHighsC, 40),
            )
            ctx.highC >= 37 -> out += HazardResult(
                rule = "earth_heat", kind = HazardKind.WARNING, category = HazardCategory.THERMAL,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "高温橙色预警",
                body = "今日最高气温 ${ctx.highC}°，午后体感炎热。",
                action = "避开正午时段，及时补水。",
                onsetHours = 2, durationHours = 8, ongoing = true,
                longTerm = ctx.persistsAbove(ctx.forecastHighsC, 37),
            )
            next3.size >= 3 && next3.all { it >= 35 } -> out += HazardResult(
                rule = "earth_heat", kind = HazardKind.WARNING, category = HazardCategory.THERMAL,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                title = "高温黄色预警",
                body = "未来三天最高气温持续在 35° 以上，午后体感闷热。",
                action = "减少午间户外活动，注意补水。",
                onsetHours = 2, durationHours = 24,
                longTerm = ctx.persistsAbove(ctx.forecastHighsC, 35),
            )
            ctx.highC >= 35 -> out += HazardResult(
                rule = "earth_heat", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                title = "高温风险",
                body = "今日最高气温约 ${ctx.highC}°，午后体感偏热。",
                action = "减少午间长时间户外停留，及时补水。",
                onsetHours = 1, durationHours = 8, ongoing = true,
                longTerm = ctx.persistsAbove(ctx.forecastHighsC, 35),
            )
        }

        // 寒潮：48h/24h 降幅 + 低温阈值；缺少昨日基准时仅给降温风险
        val yesterdayLow = ctx.yesterdayLowC
        val lows = ctx.forecastLowsC
        if (yesterdayLow != null && lows.isNotEmpty()) {
            val min24 = lows.take(1).minOrNull() ?: lows.minOrNull()!!
            val min48 = lows.take(2).minOrNull() ?: min24
            val drop24 = yesterdayLow - min24
            val drop48 = yesterdayLow - min48
            when {
                drop24 >= 16 && min24 <= 0 -> out += coldWave("寒潮红色预警", AlertSeverity.SEVERE, drop24, min24)
                drop24 >= 12 && min24 <= 0 -> out += coldWave("寒潮橙色预警", AlertSeverity.WARN, drop24, min24)
                drop24 >= 10 && min24 <= 4 -> out += coldWave("寒潮黄色预警", AlertSeverity.NOTICE, drop24, min24)
                drop48 >= 8 && min48 <= 4 -> out += coldWave("寒潮蓝色预警", AlertSeverity.INFO, drop48, min48)
            }
        }
        if (out.none { it.rule == "earth_cold" }) {
            when {
                ctx.lowC <= -25 -> out += HazardResult(
                    rule = "earth_cold", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                    severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                    title = "严寒风险",
                    body = "今日最低气温约 ${ctx.lowC}°，长时间停留在户外需注意防寒。",
                    action = "添衣保暖，缩短夜间户外停留。",
                    onsetHours = 1, durationHours = 10, ongoing = true,
                    longTerm = ctx.persistsBelow(lows, -25),
                )
                // 只有较昨日明显降温（5° 以上）才提示降温风险；常年低温并不等于降温。
                yesterdayLow != null && ctx.lowC <= 0 && yesterdayLow - ctx.lowC >= 5 -> out += HazardResult(
                    rule = "earth_cold", kind = HazardKind.RISK, category = HazardCategory.THERMAL,
                    severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                    title = "降温风险",
                    body = "今日最低气温 ${ctx.lowC}°，较昨日下降 ${yesterdayLow - ctx.lowC}°，早晚体感偏冷。",
                    action = "添衣保暖，减少夜间外出。",
                    onsetHours = 3, durationHours = 12, ongoing = true,
                )
            }
        }

        // 大风：按平均风力分级；当前数据无阵风
        val wind = ctx.wind
        if (wind != null && wind.unit == WindUnit.MPS) {
            val speed = wind.speed
            val level = when {
                speed >= 32.7 -> "大风红色预警" to AlertSeverity.SEVERE
                speed >= 24.5 -> "大风橙色预警" to AlertSeverity.WARN
                speed >= 17.2 -> "大风黄色预警" to AlertSeverity.NOTICE
                speed >= 10.8 -> "大风蓝色预警" to AlertSeverity.INFO
                else -> null
            }
            if (level != null) {
                out += HazardResult(
                    rule = "earth_wind", kind = HazardKind.WARNING, category = HazardCategory.WIND,
                    severity = level.second, certainty = AlertCertainty.OBSERVED,
                    title = level.first,
                    body = "当前平均风力 ${String.format(java.util.Locale.US, "%.1f", speed)} m/s，高空坠物风险增加。",
                    action = "收好阳台物品，远离临时搭建物。",
                    onsetHours = 1, durationHours = 6, ongoing = true,
                )
            }
        }

        // 降水/降雪：当前数据没有可靠雨量，不使用「暴雨/暴雪」官方名称；
        // 普通小雨与阴天属于日常天气，不单独生成预警卡，仅降雪、较强降水或高概率降水过程提示风险。
        val precipProb = ctx.precipProbabilityPct ?: 0
        val snowyCondition = ctx.condition.contains("雪")
        val heavyRain = ctx.condition.contains("雷") || ctx.condition.contains("中雨") ||
            ctx.condition.contains("大雨") || ctx.condition.contains("暴雨") || ctx.condition.contains("阵雨")
        val lightRainOnly = ctx.condition.contains("雨") && !heavyRain
        val raining = snowyCondition || heavyRain
        val futurePrecip = !raining && !lightRainOnly && precipProb >= 80
        if (raining || futurePrecip) {
            val snowy = ctx.highC <= 0 || snowyCondition
            val thunder = ctx.condition.contains("雷") || ctx.condition.contains("闪电")
            out += HazardResult(
                rule = "earth_precip", kind = HazardKind.RISK, category = HazardCategory.ATMOSPHERE,
                severity = AlertSeverity.NOTICE,
                certainty = if (raining) AlertCertainty.OBSERVED else AlertCertainty.LIKELY,
                title = when {
                    thunder -> "雷雨风险"
                    snowy -> "降雪风险"
                    else -> "降水风险"
                },
                body = when {
                    thunder && raining -> "正在出现雷阵雨，雷电活跃、短时雨强较大，路面湿滑。"
                    thunder -> "预计有雷阵雨过程，可能出现雷电与短时强降水。"
                    raining && snowy -> "正在降雪，路面湿滑，能见度下降。"
                    raining -> "正在降水，低洼路段可能积水，路面湿滑。"
                    snowy -> "预计有降雪过程，路面可能湿滑，能见度下降。"
                    else -> "预计有降水过程，低洼路段可能积水，路面湿滑。"
                },
                action = when {
                    thunder -> "雷雨时段远离大树、水边与金属栏杆，勿在开阔处停留。"
                    snowy -> "注意防滑，减少夜间外出。"
                    else -> "携带雨具，避开低洼路段。"
                },
                onsetHours = 1, durationHours = 6, ongoing = raining,
            )
        }

        // 强紫外线
        val uv = ctx.uvIndex
        if (uv != null && uv >= 8.0) {
            out += HazardResult(
                rule = "earth_uv", kind = HazardKind.RISK, category = HazardCategory.RADIATION,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                title = "强紫外线风险",
                body = "当前紫外线指数约 ${uv.roundToInt()}，户外辐射较强。",
                action = "做好遮阳与防晒，减少午间长时间暴露。",
                onsetHours = 1, durationHours = 6, ongoing = true,
            )
        }

        // 高海拔常驻环境提示
        if (ctx.elevationM >= 2500.0) {
            out += HazardResult(
                rule = "earth_high_altitude", kind = HazardKind.RISK, category = HazardCategory.ENVIRONMENT,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.OBSERVED,
                title = "高海拔环境提示",
                body = "海拔约 ${ctx.elevationM.roundToInt()} m，气压与含氧量偏低，体感更冷。",
                action = "放慢活动节奏，注意保暖与休息。",
                persistent = true,
            )
        }

        // 深海高压常驻环境提示
        if (ctx.model == "DEEP_SEA" || ctx.bodyId == "earth_mariana") {
            out += HazardResult(
                rule = "earth_deep_sea", kind = HazardKind.RISK, category = HazardCategory.ENVIRONMENT,
                severity = AlertSeverity.WARN, certainty = AlertCertainty.OBSERVED,
                title = "深海高压环境提示",
                body = "水深环境压力极高，水温接近冰点，能见度极低。",
                action = "仅在具备防护条件的区域内活动。",
                persistent = true,
            )
        }
        return out
    }

    private fun coldWave(title: String, severity: AlertSeverity, drop: Int, minLow: Int): HazardResult =
        HazardResult(
            rule = "earth_cold", kind = HazardKind.WARNING, category = HazardCategory.THERMAL,
            severity = severity, certainty = AlertCertainty.LIKELY,
            title = title,
            body = "最低气温将下降 $drop°，降至 $minLow°，早晚体感明显偏冷。",
            action = "添衣保暖，减少夜间外出。",
            onsetHours = 3, durationHours = 24,
        )
}
