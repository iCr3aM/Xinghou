package com.xinghou.core.domain.alerts.rules

import com.xinghou.core.domain.alerts.HazardContext
import com.xinghou.core.domain.alerts.HazardResult
import com.xinghou.core.domain.alerts.HazardRule
import com.xinghou.core.model.AlertCertainty
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind

/** 深空特殊天体与卫星活动：监测态不给无依据概率。 */
object DeepSpaceRules : HazardRule {
    override val id = "deep_space"

    private val shockIds = setOf("sn1987a", "cas_a", "tycho_snr", "sn1006", "kepler_snr")
    private val pulsarIds = setOf("crab_pulsar", "crab_nebula")
    private val novaIds = setOf("nova_t_coronae_borealis", "nova_rs_ophiuchi")
    private val geyserIds = setOf("enceladus", "europa", "triton")

    override fun evaluate(ctx: HazardContext): List<HazardResult> {
        if (ctx.isEarth || ctx.isMars || ctx.isVenus || ctx.isMoon || ctx.isMercury || ctx.isSun ||
            ctx.isGiant || ctx.isTitan || ctx.isExoplanet
        ) return emptyList()
        val id = ctx.bodyId
        val out = mutableListOf<HazardResult>()

        if (id in novaIds) {
            out += HazardResult(
                rule = "deep_nova_watch", kind = HazardKind.WATCH, category = HazardCategory.ACTIVITY,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.WATCHING,
                title = "再发新星监测",
                body = "当前处于爆发前监测状态，尚无法确定具体爆发日期；出现异常变化时更新提示。",
                action = "关注后续监测提示，提前安排观测行程。",
            )
            return out
        }
        if (id.startsWith("sgr_")) {
            out += HazardResult(
                rule = "deep_magnetar_watch", kind = HazardKind.WATCH, category = HazardCategory.RADIATION,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.WATCHING,
                title = "磁暴监测",
                body = "磁层活动处于监测状态，巨耀发极其罕见，暂无可靠概率。",
                action = "减少长时间户外停留，留意高能辐射提示。",
            )
            return out
        }
        if (id.startsWith("bh_") || id.startsWith("quasar_")) {
            when {
                ctx.condition.contains("X 射线暴") || ctx.condition.contains("耀发") ->
                    out += HazardResult(
                        rule = "deep_flare_risk", kind = HazardKind.RISK, category = HazardCategory.RADIATION,
                        severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                        title = "高能耀发风险",
                        body = "活动区亮度上升，高能辐射与光变增强。",
                        action = "观测时避开最亮区域，减少长时间高能暴露。",
                        onsetHours = 1, durationHours = 6, ongoing = true,
                    )
                ctx.condition.contains("喷流") ->
                    out += HazardResult(
                        rule = "deep_jet_risk", kind = HazardKind.RISK, category = HazardCategory.WIND,
                        severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                        title = "喷流风场风险",
                        body = "喷流方向上的高速物质流增强，附近环境扰动明显。",
                        action = "避开喷流轴向区域，选择侧向观测点。",
                        onsetHours = 1, durationHours = 8, ongoing = true,
                    )
                else -> out += HazardResult(
                    rule = "deep_flare_watch", kind = HazardKind.WATCH, category = HazardCategory.RADIATION,
                    severity = AlertSeverity.NOTICE, certainty = AlertCertainty.WATCHING,
                    title = "高能耀发监测",
                    body = "活动区处于监测状态，耀发时间与强度缺少确定周期，暂不提供百分比概率。",
                    action = "观测时避开最亮区域，注意光变。",
                )
            }
            return out
        }
        if (id == "star_betelgeuse") {
            out += HazardResult(
                rule = "deep_dust_obscure", kind = HazardKind.RISK, category = HazardCategory.ATMOSPHERE,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                title = "尘埃遮蔽风险",
                body = "星周尘埃透明度下降，表面亮度与颜色可能出现明显变化。",
                action = "选择尘埃较薄的窗口观测，留意亮度变化。",
                onsetHours = 2, durationHours = 12, ongoing = true,
            )
            return out
        }
        if (id == "star_eta_carinae") {
            out += HazardResult(
                rule = "deep_wind_collision", kind = HazardKind.RISK, category = HazardCategory.WIND,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                title = "星风碰撞风险",
                body = "双星风场碰撞增强，高速外流与尘埃抛射活动明显。",
                action = "远离强风与外流方向，选择侧向观测点。",
                onsetHours = 1, durationHours = 12, ongoing = true,
            )
            return out
        }
        if (id in shockIds) {
            out += HazardResult(
                rule = "deep_shock", kind = HazardKind.RISK, category = HazardCategory.RADIATION,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.OBSERVED,
                title = "激波环境提示",
                body = "激波与高能粒子持续活动，辐射水平显著偏高。",
                action = "保持安全距离，避免长时间停留。",
                persistent = true,
            )
            return out
        }
        if (id in pulsarIds) {
            out += HazardResult(
                rule = "deep_pulsar_wind", kind = HazardKind.RISK, category = HazardCategory.RADIATION,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.OBSERVED,
                title = "脉冲星风环境提示",
                body = "脉冲星风与同步辐射持续活动，高能环境存在波动。",
                action = "观测时避开强辐射方向，控制停留时间。",
                persistent = true,
            )
            return out
        }
        if (id == "milky_way") {
            out += HazardResult(
                rule = "deep_galaxy_view", kind = HazardKind.RISK, category = HazardCategory.ORBITAL,
                severity = AlertSeverity.INFO, certainty = AlertCertainty.OBSERVED,
                title = "银道面观测提示",
                body = "银道面活跃度随季节变化，冬夏观测条件不同。",
                action = "按季节规划观测窗口。",
                persistent = true,
            )
            return out
        }
        if (id == "io") {
            if (ctx.condition.contains("火山羽流")) {
                out += HazardResult(
                    rule = "io_plume", kind = HazardKind.RISK, category = HazardCategory.ACTIVITY,
                    severity = AlertSeverity.WARN, certainty = AlertCertainty.LIKELY,
                    title = "火山羽流风险",
                    body = "羽流活动增强，下风向区域可能受火山灰影响。",
                    action = "远离羽流方向，选择上风向区域。",
                    onsetHours = 1, durationHours = 6, ongoing = true,
                )
            }
            return out
        }
        if (id in geyserIds) {
            if (ctx.condition.contains("增强")) {
                out += HazardResult(
                    rule = "ice_geyser", kind = HazardKind.RISK, category = HazardCategory.ACTIVITY,
                    severity = AlertSeverity.NOTICE, certainty = AlertCertainty.LIKELY,
                    title = "冰喷泉风险",
                    body = "喷泉活动增强，下风向水汽与冰晶增多。",
                    action = "避开喷口下风向，注意路面结冰。",
                    onsetHours = 1, durationHours = 5, ongoing = true,
                )
            }
            return out
        }
        if (ctx.forecastKind == "EVENT" || ctx.forecastKind == "PROBABILITY") {
            out += HazardResult(
                rule = "deep_generic_watch", kind = HazardKind.WATCH, category = HazardCategory.ACTIVITY,
                severity = AlertSeverity.NOTICE, certainty = AlertCertainty.WATCHING,
                title = "活动监测",
                body = "活动处于监测状态，暂无可靠概率。",
                action = "关注后续提示，预留行程余量。",
            )
        }
        return out
    }
}
