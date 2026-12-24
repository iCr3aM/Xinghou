package com.xinghou.core.domain.climate

import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DetailMetric
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.WeatherGlyphKind
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 特殊天体（黑洞、超新星遗迹、磁星、极端系外行星与冰卫星）的离线天气引擎。
 * 主温度以 K 表示，避免普通天体 Int 摄氏度溢出；预报按确定性周期、统计概率与预警三类生成。
 */
object SpecialWeatherEngine {
    private val dateFormatter = DateTimeFormatter.ofPattern("MM/dd").withZone(ZoneId.systemDefault())
    private val weekdayNames = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    enum class Pattern {
        FLARE, MAGNETAR, SHOCK, STELLAR_WIND, PULSAR, JET, XRAY_BINARY, QUASAR,
        TITAN, VOLCANO, GEYSER, IRON_RAIN, LAVA, NOVA, GALAXY, ICE,
    }

    data class Profile(
        val pattern: Pattern,
        val baseTempK: Double,
        val swingK: Double,
        val periodHours: Double,
        val phaseOffset: Double,
        val forecastKind: String,
        val probabilityBase: Int,
        val windText: String,
        val pillText: String,
        val pillKind: PillKind,
    )

    private val profiles: Map<String, Profile> = mapOf(
        "bh_sgr_a" to Profile(Pattern.FLARE, 1.0e10, 2.0e9, 24.0, 0.12, "PROBABILITY", 55, "相对论风 1000 km/s", "耀发概率 监测中", PillKind.RADIATION),
        "bh_m87" to Profile(Pattern.FLARE, 2.0e10, 5.0e9, 168.0, 0.35, "PROBABILITY", 34, "喷流 0.99c", "磁场 4 年翻转", PillKind.RADIATION),
        "bh_cyg_x1" to Profile(Pattern.XRAY_BINARY, 1.0e7, 2.0e6, 134.4, 0.20, "DETERMINISTIC", 40, "伴星风 1500 km/s", "X 射线 双星", PillKind.RADIATION),
        "bh_ss433" to Profile(Pattern.JET, 2.0e7, 5.0e6, 313.92, 0.42, "DETERMINISTIC", 0, "喷流 0.26c", "进动 162 天", PillKind.WIND),
        "quasar_3c273" to Profile(Pattern.QUASAR, 1.0e5, 2.0e4, 2160.0, 0.15, "PROBABILITY", 30, "宽线区风 7000 km/s", "类星体 光变", PillKind.RADIATION),
        "star_betelgeuse" to Profile(Pattern.STELLAR_WIND, 3600.0, 150.0, 9600.0, 0.22, "DETERMINISTIC", 0, "星风 30 km/s", "尘埃 透明度 0.8", PillKind.DUST),
        "star_eta_carinae" to Profile(Pattern.STELLAR_WIND, 25000.0, 3000.0, 48550.0, 0.75, "DETERMINISTIC", 0, "星风碰撞 1000 km/s", "双星 5.54 年", PillKind.WIND),
        "sn1987a" to Profile(Pattern.SHOCK, 3.3e7, 2.0e6, 8760.0, 0.10, "DETERMINISTIC", 0, "激波 1500 km/s", "激波 前沿", PillKind.RADIATION),
        "crab_nebula" to Profile(Pattern.PULSAR, 14500.0, 1000.0, 24.0, 0.30, "DETERMINISTIC", 0, "脉冲星风 1500 km/s", "同步辐射 活跃", PillKind.RADIATION),
        "cas_a" to Profile(Pattern.SHOCK, 5.0e7, 3.0e6, 8760.0, 0.48, "DETERMINISTIC", 0, "激波 7500 km/s", "激波 前沿", PillKind.RADIATION),
        "tycho_snr" to Profile(Pattern.SHOCK, 5.0e7, 2.0e6, 8760.0, 0.62, "DETERMINISTIC", 0, "激波 1800 km/s", "激波 壳层", PillKind.RADIATION),
        "sgr_1806_20" to Profile(Pattern.MAGNETAR, 7.2e6, 1.0e6, 720.0, 0.18, "PROBABILITY", 25, "磁层粒子流", "磁场 10^15 G", PillKind.RADIATION),
        "sgr_j1935_2154" to Profile(Pattern.MAGNETAR, 6.0e6, 1.0e6, 720.0, 0.56, "PROBABILITY", 20, "射电暴 候选", "FRB 200428", PillKind.RADIATION),
        "titan" to Profile(Pattern.TITAN, 93.7, 3.0, 720.0, 0.35, "DETERMINISTIC", 0, "甲烷风 5 m/s", "甲烷 循环", PillKind.WIND),
        "io" to Profile(Pattern.VOLCANO, 130.0, 15.0, 42.46, 0.12, "DETERMINISTIC", 0, "火山羽流 1 km/s", "SO₂ 活跃", PillKind.DUST),
        "enceladus" to Profile(Pattern.GEYSER, 75.0, 12.0, 32.88, 0.40, "DETERMINISTIC", 0, "喷泉 400 m/s", "虎纹 喷泉", PillKind.WIND),
        "wasp_76b" to Profile(Pattern.IRON_RAIN, 2200.0, 450.0, 43.2, 0.55, "DETERMINISTIC", 0, "铁风 5 km/s", "铁雨 傍晚", PillKind.DUST),
        "cancri_55_e" to Profile(Pattern.LAVA, 2240.0, 430.0, 17.67, 0.25, "DETERMINISTIC", 0, "岩浆海热对流", "岩浆海", PillKind.TEMPERATURE),
        "bh_grs1915" to Profile(Pattern.XRAY_BINARY, 1.2e7, 3.0e6, 913.0, 0.28, "DETERMINISTIC", 0, "伴星风 1200 km/s", "X射线 双星", PillKind.RADIATION),
        "bh_v404_cyg" to Profile(Pattern.XRAY_BINARY, 1.1e7, 3.0e6, 648.0, 0.44, "PROBABILITY", 32, "伴星风 1400 km/s", "X射线 暴发", PillKind.RADIATION),
        "nova_rs_ophiuchi" to Profile(Pattern.NOVA, 8.0e6, 2.0e6, 8760.0, 0.33, "DETERMINISTIC", 0, "新星包层风 4000 km/s", "再发新星 周期约 15 年", PillKind.RADIATION),
        "nova_t_coronae_borealis" to Profile(Pattern.NOVA, 7.5e6, 2.5e6, 8760.0, 0.67, "DETERMINISTIC", 0, "新星包层风 3000 km/s", "再发新星 周期约 80 年", PillKind.RADIATION),
        "sn1006" to Profile(Pattern.SHOCK, 5.5e7, 3.0e6, 8760.0, 0.52, "DETERMINISTIC", 0, "激波 2900 km/s", "Ia型遗迹 壳层", PillKind.RADIATION),
        "kepler_snr" to Profile(Pattern.SHOCK, 5.2e7, 3.0e6, 8760.0, 0.58, "DETERMINISTIC", 0, "激波 4200 km/s", "Ia型遗迹 壳层", PillKind.RADIATION),
        "crab_pulsar" to Profile(Pattern.PULSAR, 1.0e6, 2.0e5, 24.0, 0.20, "DETERMINISTIC", 0, "脉冲星风 1500 km/s", "脉冲周期 33 ms", PillKind.RADIATION),
        "triton" to Profile(Pattern.GEYSER, 38.0, 8.0, 141.0, 0.36, "DETERMINISTIC", 0, "氮风 10 m/s", "氮冰 冻融", PillKind.WIND),
        "europa" to Profile(Pattern.GEYSER, 110.0, 18.0, 85.2, 0.48, "DETERMINISTIC", 0, "水汽羽流 300 m/s", "冰壳喷泉", PillKind.WIND),
        "ceres" to Profile(Pattern.ICE, 168.0, 25.0, 9.07, 0.31, "DETERMINISTIC", 0, "低密度尘气流", "冰幔 蒸发", PillKind.DUST),
        "kelt_9b" to Profile(Pattern.IRON_RAIN, 4000.0, 800.0, 37.0, 0.62, "DETERMINISTIC", 0, "超热大气风 10 km/s", "原子铁 大气逃逸", PillKind.DUST),
        "milky_way" to Profile(Pattern.GALAXY, 1.0e6, 2.0e5, 8760.0, 0.40, "DETERMINISTIC", 0, "银道面粒子流", "银河系 冬夏季观测", PillKind.RADIATION),
    )

    fun profileFor(bodyId: String): Profile? = profiles[bodyId]

    fun compute(base: CelestialBody, now: Long): CelestialBody {
        val profile = profiles[base.id] ?: return base
        val hours = now / 3_600_000.0
        val phase = positiveFrac(hours / profile.periodHours + profile.phaseOffset)
        val tempK = profile.baseTempK + profile.swingK * sin(2 * PI * phase)
        val prob = probability(profile, phase)
        val (condition, glyph) = conditionFor(profile.pattern, phase, tempK, prob)
        val nowLabelHour = ((hours + 8.0).toInt() % 24 + 24) % 24

        val hourly = (-1..23).map { k ->
            val tHours = hours + k
            val p = positiveFrac(tHours / profile.periodHours + profile.phaseOffset)
            val tK = profile.baseTempK + profile.swingK * sin(2 * PI * p)
            val pHour = probability(profile, p)
            val (_, g) = conditionFor(profile.pattern, p, tK, pHour)
            val label = if (k == 0) "现在" else String.format("%02d:00", (((nowLabelHour + k) % 24) + 24) % 24)
            HourlyPoint(
                timeLabel = label,
                temperatureC = 0,
                glyph = g,
                temperatureK = tK,
                probability = if (profile.forecastKind == "PROBABILITY") pHour else null,
            )
        }

        val forecast15 = (0 until 15).map { k ->
            val p = positiveFrac(phase + k * 24.0 / profile.periodHours)
            val tK = profile.baseTempK + profile.swingK * sin(2 * PI * p)
            val pDay = probability(profile, p)
            val (cond, g) = conditionFor(profile.pattern, p, tK, pDay)
            val nightPhase = positiveFrac(p + 12.0 / profile.periodHours)
            val (nightCond, nightGlyph) = conditionFor(profile.pattern, nightPhase, tK, pDay)
            val dayMillis = now + k * 86_400_000L
            ForecastDay(
                label = when (k) { 0 -> "今天"; 1 -> "明天"; else -> weekdayNames[Instant.ofEpochMilli(dayMillis).atZone(ZoneId.systemDefault()).dayOfWeek.value - 1] },
                dateText = dateFormatter.format(Instant.ofEpochMilli(dayMillis)),
                condition = cond,
                glyph = g,
                lowC = 0,
                highC = 0,
                nightCondition = nightCond,
                nightGlyph = nightGlyph,
                windText = profile.windText,
                lowK = profile.baseTempK - kotlin.math.abs(profile.swingK) * minOf(1.0, 24.0 / profile.periodHours),
                highK = profile.baseTempK + kotlin.math.abs(profile.swingK) * minOf(1.0, 24.0 / profile.periodHours),
                probability = if (profile.forecastKind == "PROBABILITY") pDay else null,
            )
        }
        val highK = forecast15.first().highK ?: tempK
        val lowK = forecast15.first().lowK ?: tempK
        val pill = base.environmentPill.copy(text = profile.pillText, kind = profile.pillKind)
        val details = if (base.details.isNotEmpty()) {
            base.details.mapIndexed { index, metric ->
                if (index == 1) metric.copy(caption = if (profile.forecastKind == "PROBABILITY") "未来 24 小时概率约 $prob%" else metric.caption) else metric
            }
        } else {
            specialDetails(base, profile, condition, tempK, prob, phase)
        }
        val advice = specialAdvice(profile, condition)
        return base.copy(
            temperatureC = 0,
            highC = 0,
            lowC = 0,
            extremeTemperatureK = tempK,
            extremeHighK = highK,
            extremeLowK = lowK,
            condition = condition,
            forecast = forecast15.take(3),
            forecast15 = forecast15,
            hourly = hourly,
            environmentPill = pill,
            details = details,
            advice = advice,
            forecastKind = profile.forecastKind,
            solarElevationDeg = 90.0 * sin(2.0 * PI * phase),
        )
    }

    private fun positiveFrac(x: Double): Double = ((x % 1.0) + 1.0) % 1.0

    private fun probability(profile: Profile, phase: Double): Int {
        if (profile.forecastKind != "PROBABILITY") return 0
        val wave = 0.5 + 0.5 * sin(2 * PI * (phase + 0.15))
        return (profile.probabilityBase + wave * 40).roundToInt().coerceIn(3, 98)
    }

    private fun conditionFor(pattern: Pattern, phase: Double, tempK: Double, prob: Int): Pair<String, WeatherGlyphKind> =
        when (pattern) {
            Pattern.FLARE -> when {
                prob >= 72 -> "强耀发" to WeatherGlyphKind.FLARE
                prob >= 46 -> "耀发" to WeatherGlyphKind.FLARE
                prob >= 26 -> "微耀" to WeatherGlyphKind.SUN
                else -> "宁和" to WeatherGlyphKind.SUN
            }
            Pattern.XRAY_BINARY -> if (phase in 0.08..0.42) "X 射线暴" to WeatherGlyphKind.FLARE else "吸积稳定" to WeatherGlyphKind.SUN
            Pattern.JET -> if (phase < 0.5) "喷流朝向" to WeatherGlyphKind.FLARE else "喷流背离" to WeatherGlyphKind.DUST
            Pattern.QUASAR -> if (prob >= 50) "吸积活跃" to WeatherGlyphKind.FLARE else "吸积平稳" to WeatherGlyphKind.SUN
            Pattern.STELLAR_WIND -> if (phase < 0.45) "尘埃 遮蔽" to WeatherGlyphKind.DUST else "星风 强烈" to WeatherGlyphKind.DUST
            Pattern.SHOCK -> "激波 活跃" to WeatherGlyphKind.SHOCK
            Pattern.PULSAR -> "脉冲星风" to WeatherGlyphKind.SHOCK
            Pattern.MAGNETAR -> when {
                prob >= 55 -> "巨耀发警戒" to WeatherGlyphKind.MAGNETAR
                prob >= 35 -> "暴发活跃" to WeatherGlyphKind.FLARE
                prob >= 18 -> "磁层扰动" to WeatherGlyphKind.MAGNETAR
                else -> "磁层宁静" to WeatherGlyphKind.SUN
            }
            Pattern.TITAN -> if (phase in 0.35..0.62) "甲烷雨" to WeatherGlyphKind.RAIN else if (phase < 0.35) "甲烷云" to WeatherGlyphKind.CLOUD else "橙色霾" to WeatherGlyphKind.DUST
            Pattern.VOLCANO -> if (phase in 0.20..0.55) "火山羽流" to WeatherGlyphKind.PLUME else "SO₂ 霜" to WeatherGlyphKind.DUST
            Pattern.GEYSER -> if (phase in 0.25..0.65) "冰喷泉 增强" to WeatherGlyphKind.GEYSER else "冰喷泉 减弱" to WeatherGlyphKind.SNOW
            Pattern.IRON_RAIN -> if (phase in 0.42..0.68) "铁雨 傍晚" to WeatherGlyphKind.IRON_RAIN else "铁风" to WeatherGlyphKind.DUST
            Pattern.LAVA -> if (phase in 0.30..0.70) "岩浆海" to WeatherGlyphKind.LAVA else "火山云" to WeatherGlyphKind.CLOUD
            Pattern.NOVA -> if (phase in 0.40..0.62) "新星爆发" to WeatherGlyphKind.FLARE else "新星宁静" to WeatherGlyphKind.SUN
            Pattern.GALAXY -> if (phase in 0.25..0.75) "银道面活跃" to WeatherGlyphKind.SUN else "银道面宁静" to WeatherGlyphKind.CLOUD
            Pattern.ICE -> if (phase in 0.35..0.65) "冰面升温" to WeatherGlyphKind.SUN else "冰面低温" to WeatherGlyphKind.SNOW
        }

    private fun specialDetails(
        base: CelestialBody,
        profile: Profile,
        condition: String,
        tempK: Double,
        prob: Int,
        phase: Double,
    ): List<DetailMetric> {
        val metrics = mutableListOf<DetailMetric>()
        metrics += DetailMetric("温度口径", base.primaryMetricLabel, "当前查看层本征温度")
        metrics += DetailMetric(
            title = "活动状态",
            value = condition,
            caption = if (profile.forecastKind == "PROBABILITY") "未来 24 小时概率约 $prob%" else "按物理周期与相位推演",
            meterFraction = when (profile.forecastKind) {
                "PROBABILITY" -> prob / 100f
                else -> (0.5 + 0.5 * sin(2 * PI * phase)).toFloat()
            },
        )
        metrics += DetailMetric("周期与节律", String.format("%.2f h", profile.periodHours), "查看层本地参考周期")
        metrics += DetailMetric("风场与流动", profile.windText, "查看层等离子体或大气流动")
        return metrics
    }

    private fun specialAdvice(profile: Profile, condition: String): List<LifeAdvice> {
        val isProb = profile.forecastKind == "PROBABILITY"
        return listOf(
            LifeAdvice("安全观景", "shield", AdviceIcon.SHIELD, reason = "$condition，辐射与粒子通量偏高", detail = "仅在专业隔离环境或远距离观测时查看，避免不受保护的暴露。"),
            LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, reason = if (isProb) "活动概率处于波动期" else "周期窗口可预测", detail = "优先选择活动平稳的窗口观景，提前查看天气与能见度变化。"),
            LifeAdvice("温控穿搭", "thermo", AdviceIcon.THERMO, reason = "本征温度极端，温差变化快", detail = "检查保温与密封装备，缩短户外停留并预留安全撤离时间。"),
            LifeAdvice("风场留意", "wind", AdviceIcon.WIND, reason = profile.windText, detail = "固定随身物品并避开高速气流或抛射物影响区域。"),
            LifeAdvice("安全防护", "sun", AdviceIcon.SUN, reason = if (isProb) "耀发或暴发可能瞬时增强" else "激波与高能辐射持续存在", detail = "出现异常提示时立即停止观景并进入安全区域。"),
            LifeAdvice("休息节律", "pulse", AdviceIcon.PULSE, reason = "活动强度变化明显", detail = "合理安排观景与休息时间，遇活动增强时减少户外停留。"),
        )
    }
}
