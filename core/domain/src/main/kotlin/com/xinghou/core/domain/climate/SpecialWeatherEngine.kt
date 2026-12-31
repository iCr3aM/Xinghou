package com.xinghou.core.domain.climate

import com.xinghou.core.domain.alerts.AlertEngine
import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.AlertInput
import com.xinghou.core.model.AtmosphericMetrics
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DayActual
import com.xinghou.core.model.EventRateSpec
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo
import com.xinghou.core.model.WindUnit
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
        TITAN, VOLCANO, GEYSER, IRON_RAIN, LAVA, ROCK_RAIN, NOVA, GALAXY, ICE,
        ASTEROID, WHITE_DWARF, BROWN_DWARF, PROBE,
        HABITABLE, BARE_ROCK, HOT_EXO,
        DEEP_PROBE, SILENT_PROBE,
    }

    data class Profile(
        val pattern: Pattern,
        val baseTempK: Double,
        val swingK: Double,
        val periodHours: Double,
        val phaseOffset: Double,
        val forecastKind: String,
        val windText: String,
        val pillText: String,
        val pillKind: PillKind,
        val periodKind: String = "NONE",
        val orbitPeriodHours: Double? = null,
        val precessionPeriodHours: Double? = null,
        val eventRate: EventRateSpec? = null,
    )

    private const val SGR_A_FLARES_URL = "https://arxiv.org/abs/2307.11821"
    private const val M87_POLARIZATION_URL = "https://doi.org/10.1051/0004-6361/202555855"
    private const val SGR_1806_URL = "https://swift.gsfc.nasa.gov/results/publist/Palmer_Nature_434_1107_2005.pdf"
    private const val SGR_J1935_URL = "https://arxiv.org/abs/2005.11178"
    private const val RS_OPH_URL = "https://arxiv.org/abs/2205.03232"
    private const val T_CRB_URL = "https://arxiv.org/abs/2607.15245"

    /** 仅 Sgr A* 有文献日发生率（1–2 次/天），其余活动对象一律 WATCH 不给概率。 */
    private val SGR_A_EVENT_RATE = EventRateSpec(
        mode = "POISSON",
        ratePerDayMin = 1.0,
        ratePerDayMax = 2.0,
        referenceUrl = SGR_A_FLARES_URL,
        calibrated = true,
    )

    private fun watchRate(url: String) = EventRateSpec(mode = "WATCH", referenceUrl = url, calibrated = false)

    private val profiles: Map<String, Profile> = mapOf(
        "bh_sgr_a" to Profile(Pattern.FLARE, 1.0e10, 0.0, 24.0, 0.12, "PROBABILITY", "相对论风 1000 km/s", "耀发 1–2 次/天", PillKind.RADIATION, "NONE", null, null, SGR_A_EVENT_RATE),
        "bh_m87" to Profile(Pattern.FLARE, 2.0e10, 0.0, 24.0, 0.35, "PROBABILITY", "喷流 0.99c", "磁场 偏振反转", PillKind.RADIATION, "NONE", null, null, watchRate(M87_POLARIZATION_URL)),
        "bh_cyg_x1" to Profile(Pattern.XRAY_BINARY, 1.0e7, 2.0e6, 134.40, 0.20, "DETERMINISTIC", "伴星风 1500 km/s", "X 射线 双星", PillKind.RADIATION, "ORBIT"),
        "bh_ss433" to Profile(Pattern.JET, 2.0e7, 5.0e6, 3897.6, 0.42, "DETERMINISTIC", "喷流 0.26c", "进动 162.4 天", PillKind.WIND, "PRECESSION", 313.92, 3897.6),
        "quasar_3c273" to Profile(Pattern.QUASAR, 1.0e5, 0.0, 24.0, 0.15, "PROBABILITY", "宽线区风 7000 km/s", "类星体 光变", PillKind.RADIATION, "NONE", null, null, watchRate("")),
        "star_betelgeuse" to Profile(Pattern.STELLAR_WIND, 3600.0, 150.0, 9600.0, 0.22, "DETERMINISTIC", "星风 30 km/s", "尘埃 透明度 0.8", PillKind.DUST, "NONE"),
        "star_eta_carinae" to Profile(Pattern.STELLAR_WIND, 25000.0, 3000.0, 48550.0, 0.75, "DETERMINISTIC", "星风碰撞 1000 km/s", "双星 5.54 年", PillKind.WIND, "ORBIT"),
        "sn1987a" to Profile(Pattern.SHOCK, 3.3e7, 0.0, 24.0, 0.10, "DETERMINISTIC", "激波 1500 km/s", "激波 前沿", PillKind.RADIATION, "NONE", null, null, watchRate("")),
        "crab_nebula" to Profile(Pattern.PULSAR, 14500.0, 0.0, 24.0, 0.30, "DETERMINISTIC", "脉冲星风 1500 km/s", "同步辐射 活跃", PillKind.RADIATION, "NONE", null, null, watchRate("")),
        "cas_a" to Profile(Pattern.SHOCK, 5.0e7, 0.0, 24.0, 0.48, "DETERMINISTIC", "激波 7500 km/s", "激波 前沿", PillKind.RADIATION, "NONE", null, null, watchRate("")),
        "tycho_snr" to Profile(Pattern.SHOCK, 5.0e7, 0.0, 24.0, 0.62, "DETERMINISTIC", "激波 1800 km/s", "激波 壳层", PillKind.RADIATION, "NONE", null, null, watchRate("")),
        "sgr_1806_20" to Profile(Pattern.MAGNETAR, 7.2e6, 0.0, 24.0, 0.18, "PROBABILITY", "磁层粒子流", "磁场 10^15 G", PillKind.RADIATION, "NONE", null, null, watchRate(SGR_1806_URL)),
        "sgr_j1935_2154" to Profile(Pattern.MAGNETAR, 6.0e6, 0.0, 24.0, 0.56, "PROBABILITY", "射电暴 候选", "FRB 200428", PillKind.RADIATION, "NONE", null, null, watchRate(SGR_J1935_URL)),
        "titan" to Profile(Pattern.TITAN, 93.7, 3.0, 382.69, 0.35, "DETERMINISTIC", "甲烷风 5 m/s", "甲烷 循环", PillKind.WIND, "SOLAR_DAY"),
        // 木卫一表面均温 ~110 K（Diviner/Galileo 夜温 90–95 K），热点 >1600 K 仅限火山口局部。
        "io" to Profile(Pattern.VOLCANO, 110.0, 20.0, 42.46, 0.12, "DETERMINISTIC", "火山羽流 1 km/s", "SO₂ 活跃", PillKind.DUST, "ORBIT"),
        "enceladus" to Profile(Pattern.GEYSER, 75.0, 12.0, 32.89, 0.40, "DETERMINISTIC", "喷泉 400 m/s", "虎纹 喷泉", PillKind.WIND, "ORBIT"),
        // WASP-76b：Spitzer 昼侧 ~2500 K、夜侧 ~1300–1500 K（May & Komacek 2021）；ESPRESSO 晨线铁蒸气→夜侧凝铁雨（Ehrenreich 2020）。
        "wasp_76b" to Profile(Pattern.IRON_RAIN, 1950.0, 550.0, 43.44, 0.55, "DETERMINISTIC", "铁风 5 km/s", "铁雨 傍晚", PillKind.DUST, "ORBIT"),
        // 55 Cancri e：JWST MIRI 昼侧 ~1800 K（Hu et al. 2024, Nature；大气再分配使昼侧低于裸岩上限）。
        "cancri_55_e" to Profile(Pattern.LAVA, 1800.0, 450.0, 17.68, 0.25, "DETERMINISTIC", "岩浆海热对流", "岩浆海", PillKind.TEMPERATURE, "ORBIT"),
        // K2-141b：Spitzer 昼侧 2049 K（Zieba et al. 2022, A&A）；超音速风 ~1.75 km/s（Nguyen et al. 2020, MNRAS 岩雨-岩浆洋模型）。
        "k2_141b" to Profile(Pattern.ROCK_RAIN, 2049.0, 300.0, 6.728, 0.30, "DETERMINISTIC", "超音速风 1.75 km/s", "岩雨 循环", PillKind.TEMPERATURE, "ORBIT"),
        "bh_grs1915" to Profile(Pattern.XRAY_BINARY, 1.2e7, 3.0e6, 812.4, 0.28, "DETERMINISTIC", "伴星风 1200 km/s", "X射线 微类星体", PillKind.RADIATION, "ORBIT"),
        "bh_v404_cyg" to Profile(Pattern.XRAY_BINARY, 1.1e7, 3.0e6, 155.35, 0.44, "DETERMINISTIC", "伴星风 1400 km/s", "X射线 暴发", PillKind.RADIATION, "ORBIT"),
        "nova_rs_ophiuchi" to Profile(Pattern.NOVA, 8.0e6, 0.0, 24.0, 0.33, "EVENT", "新星包层风 4000 km/s", "再发新星 再发间隔约 15 年", PillKind.RADIATION, "NONE", null, null, watchRate(RS_OPH_URL)),
        "nova_t_coronae_borealis" to Profile(Pattern.NOVA, 7.5e6, 0.0, 24.0, 0.67, "EVENT", "新星包层风 3000 km/s", "再发新星 再发间隔约 80 年", PillKind.RADIATION, "NONE", null, null, watchRate(T_CRB_URL)),
        "sn1006" to Profile(Pattern.SHOCK, 5.5e7, 0.0, 24.0, 0.52, "DETERMINISTIC", "激波 2900 km/s", "Ia型遗迹 壳层", PillKind.RADIATION, "NONE", null, null, watchRate("")),
        "kepler_snr" to Profile(Pattern.SHOCK, 5.2e7, 0.0, 24.0, 0.58, "DETERMINISTIC", "激波 4200 km/s", "Ia型遗迹 壳层", PillKind.RADIATION, "NONE", null, null, watchRate("")),
        "crab_pulsar" to Profile(Pattern.PULSAR, 1.0e6, 0.0, 24.0, 0.20, "DETERMINISTIC", "脉冲星风 1500 km/s", "脉冲周期 33 ms", PillKind.RADIATION, "NONE", null, null, watchRate("")),
        "triton" to Profile(Pattern.GEYSER, 38.0, 8.0, 141.04, 0.36, "DETERMINISTIC", "氮风 10 m/s", "氮冰 冻融", PillKind.WIND, "ORBIT"),
        "europa" to Profile(Pattern.GEYSER, 110.0, 18.0, 85.23, 0.48, "DETERMINISTIC", "水汽羽流 300 m/s", "冰壳喷泉", PillKind.WIND, "ORBIT"),
        "ceres" to Profile(Pattern.ICE, 168.0, 25.0, 9.07, 0.31, "DETERMINISTIC", "低密度尘气流", "冰幔 蒸发", PillKind.DUST, "SOLAR_DAY"),
        // KELT-9b：TESS 昼侧 4600 K / 夜侧 3040 K（Wong et al. 2020, AJ）；KPF 2026 实测昼侧风 11.7 km/s。
        "kelt_9b" to Profile(Pattern.IRON_RAIN, 3820.0, 780.0, 35.547, 0.62, "DETERMINISTIC", "超热大气风 11.7 km/s", "原子铁 大气逃逸", PillKind.DUST, "ORBIT"),
        "milky_way" to Profile(Pattern.GALAXY, 1.0e6, 0.0, 24.0, 0.40, "DETERMINISTIC", "银道面粒子流", "银河系 冬夏季观测", PillKind.RADIATION, "NONE", null, null, watchRate("")),
        // 第一梯队拓展（2026-12-31 调研）：小行星/彗星/冰卫星/致密星/深空平台
        // 贝努：OSIRIS-REx 实测赤道昼约 127 °C、夜约 −73 °C（NASA 两种年份口径），自转 4.296 h。
        "bennu" to Profile(Pattern.ASTEROID, 300.0, 100.0, 4.296, 0.30, "DETERMINISTIC", "微重力 扬尘", "颗粒弹射 300+", PillKind.DUST, "SOLAR_DAY"),
        // 67P：Rosetta/VIRTIS 昼侧 180–230 K、全盘平均约 205 K；自转 12.4 h，水冰昼升华夜再凝。
        "comet_67p" to Profile(Pattern.GEYSER, 205.0, 25.0, 12.4, 0.35, "DETERMINISTIC", "昼侧升华喷流", "水冰 日循环", PillKind.WIND, "SOLAR_DAY"),
        // 冥卫一：New Horizons REX 昼 47.2 K / 夜 40.9 K；与冥王星互锁 6.387 天。
        "charon" to Profile(Pattern.ICE, 44.0, 4.0, 153.29, 0.50, "DETERMINISTIC", "无大气 静风", "托林 极冠", PillKind.TEMPERATURE, "ORBIT"),
        // 土卫一：CIRS 约 64 K，昼热异常 74–88 K 低于预期；2024 年 Nature 推断年轻地下海洋。
        "mimas" to Profile(Pattern.ICE, 64.0, 8.0, 22.62, 0.20, "DETERMINISTIC", "无大气 静风", "年轻 地下海洋", PillKind.TEMPERATURE, "SOLAR_DAY"),
        // 天卫五：平均约 60 K、日下点 84–86 K（Voyager 2 IRIS）；轨道 1.413 天互锁。
        "miranda" to Profile(Pattern.ICE, 60.0, 12.0, 33.91, 0.40, "DETERMINISTIC", "无大气 静风", "Verona Rupes", PillKind.TEMPERATURE, "ORBIT"),
        // 天狼星 B：Teff 25,200±200 K（氢大气模型），半径 5,634 km，光度仅 0.02 L☉，稳态。
        "star_sirius_b" to Profile(Pattern.WHITE_DWARF, 25200.0, 0.0, 24.0, 0.50, "DETERMINISTIC", "氢层 静默", "高温 稳态", PillKind.TEMPERATURE, "NONE"),
        // Luhman 16B：Teff ~1,200–1,300 K，HST 光变 7–11%，自转 5.28 h（变云）。
        "star_luhman_16b" to Profile(Pattern.BROWN_DWARF, 1250.0, 60.0, 5.28, 0.30, "DETERMINISTIC", "云带环流", "变云 光变", PillKind.TEMPERATURE, "SOLAR_DAY"),
        // 船帆座脉冲星：表面约 0.68 MK（磁场氢大气模型，Chandra）；P=89.3 ms；glitch 约每 3 年（WATCH）。
        "vela_pulsar" to Profile(Pattern.PULSAR, 680000.0, 0.0, 24.0, 0.45, "DETERMINISTIC", "脉冲星风 0.7c", "glitch 约每 3 年", PillKind.RADIATION, "NONE", null, null, watchRate("")),
        // JWST @ 日地 L2：热侧 300 K / 冷侧 40 K，五层遮阳板 200 kW→约 1 W；晕轨道约 6 个月。
        "jwst_l2" to Profile(Pattern.PROBE, 170.0, 130.0, 24.0, 0.50, "DETERMINISTIC", "无风 深空", "遮阳板 能量漏斗", PillKind.TEMPERATURE, "NONE"),
        // 系外行星批次 C（2026-12-31 调研口径）：TRAPPIST-1 家族 + 裸岩 + 热木星 + 宜居带候选
        // TRAPPIST-1b：JWST 昼侧 490±17 K（裸岩，无热点偏移）；轨道 1.5109 天。
        "trappist_1b" to Profile(Pattern.BARE_ROCK, 490.0, 30.0, 36.26, 0.35, "DETERMINISTIC", "无大气 静风", "裸岩 无大气", PillKind.TEMPERATURE, "ORBIT"),
        // TRAPPIST-1c：JWST 相位曲线 380±31 K（薄大气再分配口径）；轨道 2.4218 天。
        "trappist_1c" to Profile(Pattern.BARE_ROCK, 380.0, 30.0, 58.12, 0.20, "DETERMINISTIC", "无大气 静风", "薄大气 争议", PillKind.TEMPERATURE, "ORBIT"),
        // TRAPPIST-1d：Teq ≈ 265 K（宜居带内缘）；轨道 4.0496 天。
        "trappist_1d" to Profile(Pattern.HABITABLE, 265.0, 20.0, 97.19, 0.30, "DETERMINISTIC", "环星气流", "宜居带 候选", PillKind.TEMPERATURE, "ORBIT"),
        // TRAPPIST-1f：Teq ≈ 202 K；轨道 9.2067 天。
        "trappist_1f" to Profile(Pattern.HABITABLE, 202.0, 15.0, 220.96, 0.45, "DETERMINISTIC", "环星气流", "宜居带 候选", PillKind.TEMPERATURE, "ORBIT"),
        // TRAPPIST-1g：Teq ≈ 181 K；轨道 12.352 天。
        "trappist_1g" to Profile(Pattern.HABITABLE, 181.0, 12.0, 296.45, 0.60, "DETERMINISTIC", "环星气流", "宜居带 候选", PillKind.TEMPERATURE, "ORBIT"),
        // TRAPPIST-1h：Teq ≈ 148 K（宜居带外缘）；轨道 18.773 天。
        "trappist_1h" to Profile(Pattern.ICE, 148.0, 10.0, 450.55, 0.25, "DETERMINISTIC", "无大气 静风", "寒冷 候选", PillKind.TEMPERATURE, "ORBIT"),
        // LHS 3844b：Spitzer 昼侧 770 K、夜侧近室温坍缩（裸岩无热点偏移）；轨道 0.4465 天。
        "lhs_3844b" to Profile(Pattern.BARE_ROCK, 410.0, 360.0, 10.72, 0.30, "DETERMINISTIC", "无大气 静风", "裸岩 无热点偏移", PillKind.TEMPERATURE, "ORBIT"),
        // Kepler-10b：昼侧 >1,370 °C 岩浆海并拖出岩石蒸气彗尾；轨道 0.8375 天。
        "kepler_10b" to Profile(Pattern.LAVA, 1700.0, 250.0, 20.10, 0.40, "DETERMINISTIC", "岩浆蒸汽 外流", "岩浆海 彗尾", PillKind.TEMPERATURE, "ORBIT"),
        // WASP-121b：昼侧约 2,700 K / 夜侧约 1,800 K；金属云与刚玉"宝石雨"、水循环（HST/JWST 口径）；轨道 1.2747 天。
        "wasp_121b" to Profile(Pattern.HOT_EXO, 2250.0, 450.0, 30.59, 0.55, "DETERMINISTIC", "超速环流", "金属云 宝石雨", PillKind.DUST, "ORBIT"),
        // Kepler-16b：环双星气态巨行星，Teq ≈ 188 K，双日落；轨道 228.8 天。
        "kepler_16b" to Profile(Pattern.HABITABLE, 188.0, 15.0, 5490.6, 0.50, "DETERMINISTIC", "环星气流", "双日落", PillKind.TEMPERATURE, "NONE"),
        // TOI-700 d：Teq ≈ 269 K（TESS 宜居带候选）；轨道 37.42 天。
        "toi_700_d" to Profile(Pattern.HABITABLE, 269.0, 15.0, 898.1, 0.40, "DETERMINISTIC", "环星气流", "宜居带 候选", PillKind.TEMPERATURE, "NONE"),
        // Ross 128b：Teq ≈ 213–301 K（M 矮星耀发风险）；轨道 9.86 天。
        "ross_128b" to Profile(Pattern.HABITABLE, 260.0, 45.0, 236.6, 0.20, "DETERMINISTIC", "环星气流", "耀发风险", PillKind.RADIATION, "ORBIT"),
        // 人造天体批次 D（2026-12-31 调研口径）：旅行者 1/2 + 先驱者 10/11（合并卡"旅行者号与日球层顶"已拆分移除）
        // 旅行者 1 号：VLISM 等离子体约 4 万 K（Richardson 2019 区间 3–5 万 K）；2026-11 达一光日（约 172.5 AU）；巡航 17 km/s。
        "voyager_1" to Profile(Pattern.DEEP_PROBE, 40000.0, 5000.0, 24.0, 0.20, "DETERMINISTIC", "巡航 17 km/s", "一光日 之远", PillKind.TEMPERATURE, "NONE"),
        // 旅行者 2 号：穿越日球层顶时 PLS 原位实测 3–5 万 K（Richardson 2019）；约 143 AU；巡航 15 km/s。
        "voyager_2" to Profile(Pattern.DEEP_PROBE, 40000.0, 7000.0, 24.0, 0.60, "DETERMINISTIC", "巡航 15 km/s", "穿越 日球层顶", PillKind.TEMPERATURE, "NONE"),
        // 先驱者 10 号：2003 年最后信号后静默；RTG 核心余温约 800 K 为模型推算（SNAP-19 热端设计值）；约 139 AU；漂航 12 km/s。
        "pioneer_10" to Profile(Pattern.SILENT_PROBE, 800.0, 30.0, 24.0, 0.40, "DETERMINISTIC", "漂航 12 km/s", "遥指 毕宿五", PillKind.TEMPERATURE, "NONE"),
        // 先驱者 11 号：1995 年停止联系后静默；RTG 核心余温约 780 K 模型推算；约 117 AU；漂航 11 km/s。
        "pioneer_11" to Profile(Pattern.SILENT_PROBE, 780.0, 30.0, 24.0, 0.70, "DETERMINISTIC", "漂航 11 km/s", "天鹰 引路", PillKind.TEMPERATURE, "NONE"),
    )

    fun profileFor(bodyId: String): Profile? = profiles[bodyId]

    fun compute(base: CelestialBody, now: Long): CelestialBody {
        val profile = profiles[base.id] ?: return base
        val hours = now / 3_600_000.0
        val phase = positiveFrac(hours / profile.periodHours + profile.phaseOffset)
        val tempK = profile.baseTempK + profile.swingK * sin(2 * PI * phase)
        val prob = probability(profile, 24.0)
        val probHour = probability(profile, 1.0)
        val (condition, glyph) = conditionFor(profile.pattern, phase, tempK, probHour, profile.forecastKind)
        val localHour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour
        val wind = WindInfo.parse(profile.windText)
            ?: WindInfo(speed = 0.0, unit = WindUnit.TEXT, directionDeg = null, label = profile.windText)

        val hourly = (-1..23).map { k ->
            val tHours = hours + k
            val p = positiveFrac(tHours / profile.periodHours + profile.phaseOffset)
            val tK = profile.baseTempK + profile.swingK * sin(2 * PI * p)
            val pHour = probability(profile, 1.0)
            val (_, g) = conditionFor(profile.pattern, p, tK, pHour, profile.forecastKind)
            val label = if (k == 0) "现在" else String.format(java.util.Locale.US, "%02d:00", (((localHour + k) % 24) + 24) % 24)
            HourlyPoint(
                timeLabel = label,
                temperatureC = 0,
                glyph = g,
                temperatureK = tK,
                probability = pHour,
                wind = wind,
                probabilityCalibrated = pHour != null,
            )
        }

        val forecast15 = (0 until 15).map { k ->
            val p = positiveFrac(phase + k * 24.0 / profile.periodHours)
            val tK = profile.baseTempK + profile.swingK * sin(2 * PI * p)
            val pDay = probability(profile, 24.0)
            val pCond = probHour ?: pDay
            val (cond, g) = conditionFor(profile.pattern, p, tK, pCond, profile.forecastKind)
            val nightPhase = positiveFrac(p + 12.0 / profile.periodHours)
            val (nightCond, nightGlyph) = conditionFor(profile.pattern, nightPhase, tK, pCond, profile.forecastKind)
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
                probability = pDay,
                wind = wind,
                probabilityCalibrated = pDay != null,
            )
        }
        val temps = hourly.mapNotNull { it.temperatureK } + tempK
        val highK = temps.maxOrNull() ?: tempK
        val lowK = temps.minOrNull() ?: tempK
        val pill = base.environmentPill.copy(text = profile.pillText, kind = profile.pillKind)
        val details = base.details.mapIndexed { index, metric ->
            if (index == 1) {
                val caption = when {
                    profile.forecastKind == "PROBABILITY" && prob != null -> "24 小时活动概率约 $prob%"
                    profile.forecastKind == "PROBABILITY" -> "未来 24 小时概率 监测中"
                    else -> metric.caption
                }
                metric.copy(caption = caption)
            } else metric
        }
        val advice = specialAdvice(profile, condition, prob != null)
        val yesterday = specialDayActual(profile, now - 86_400_000L)
        val metrics = AtmosphericMetrics(
            pressureHpa = null,
            pressureText = null,
            humidityPct = if (profile.pattern == Pattern.TITAN) 55.0 else null,
            visibilityKm = null,
            uvIndex = null,
            radiationLevel = profile.pillText,
            dustTau = null,
            precipProbabilityPct = if (profile.forecastKind == "PROBABILITY") prob else null,
            precipMm = null,
            cloudCoverPct = null,
        )
        val alertInput = AlertInput(
            bodyId = base.id,
            parentBodyId = base.parentBodyId,
            condition = condition,
            temperatureC = 0,
            highC = 0,
            lowC = 0,
            dustLevel = null,
            dustTau = null,
            wind = wind,
            visibilityKm = null,
            precipProbabilityPct = if (profile.forecastKind == "PROBABILITY") prob else null,
            probabilityPct = prob,
            solarElevationDeg = null,
            localHour = localHour,
            periodPhase = phase.toFloat(),
            forecastKind = profile.forecastKind,
            bodyType = base.bodyType.name,
            diurnalRangeK = kotlin.math.abs(profile.swingK) * 2.0,
            extremeTemperatureK = tempK,
        )
        val alerts = AlertEngine.generate(alertInput, now)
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
            solarElevationDeg = 0.0,
            metrics = metrics,
            wind = wind,
            yesterday = yesterday,
            alerts = alerts,
        )
    }

    private fun specialDayActual(profile: Profile, whenMillis: Long): DayActual {
        val hours = whenMillis / 3_600_000.0
        val phase = positiveFrac(hours / profile.periodHours + profile.phaseOffset)
        val tempK = profile.baseTempK + profile.swingK * sin(2 * PI * phase)
        val prob = probability(profile, 24.0)
        val probHour = probability(profile, 1.0)
        val (condition, glyph) = conditionFor(profile.pattern, phase, tempK, probHour, profile.forecastKind)
        val nightPhase = positiveFrac(phase + 12.0 / profile.periodHours)
        val (nightCond, nightGlyph) = conditionFor(profile.pattern, nightPhase, tempK, probHour, profile.forecastKind)
        val wind = WindInfo.parse(profile.windText)
            ?: WindInfo(speed = 0.0, unit = WindUnit.TEXT, directionDeg = null, label = profile.windText)
        return DayActual(
            dateText = dateFormatter.format(Instant.ofEpochMilli(whenMillis)),
            condition = condition,
            glyph = glyph,
            nightCondition = nightCond,
            nightGlyph = nightGlyph,
            lowC = 0,
            highC = 0,
            lowK = profile.baseTempK - kotlin.math.abs(profile.swingK) * minOf(1.0, 24.0 / profile.periodHours),
            highK = profile.baseTempK + kotlin.math.abs(profile.swingK) * minOf(1.0, 24.0 / profile.periodHours),
            wind = wind,
        )
    }

    private fun positiveFrac(x: Double): Double = ((x % 1.0) + 1.0) % 1.0

    private fun probability(profile: Profile, windowHours: Double): Int? {
        if (profile.forecastKind != "PROBABILITY") return null
        return probabilityWindow(profile.eventRate, windowHours)
    }

    private fun conditionFor(
        pattern: Pattern,
        phase: Double,
        tempK: Double,
        prob: Int?,
        forecastKind: String = "DETERMINISTIC",
    ): Pair<String, WeatherGlyphKind> =
        when (pattern) {
            Pattern.FLARE -> when {
                prob == null -> "监测中" to WeatherGlyphKind.SUN
                prob >= 72 -> "强耀发" to WeatherGlyphKind.FLARE
                prob >= 46 -> "耀发" to WeatherGlyphKind.FLARE
                prob >= 26 -> "微耀" to WeatherGlyphKind.SUN
                else -> "宁和" to WeatherGlyphKind.SUN
            }
            Pattern.XRAY_BINARY -> "吸积稳定" to WeatherGlyphKind.SUN
            Pattern.JET -> if (phase < 0.5) "喷流朝向" to WeatherGlyphKind.FLARE else "喷流背离" to WeatherGlyphKind.DUST
            Pattern.QUASAR -> when {
                prob == null -> "监测中" to WeatherGlyphKind.SUN
                prob >= 50 -> "吸积活跃" to WeatherGlyphKind.FLARE
                else -> "吸积平稳" to WeatherGlyphKind.SUN
            }
            Pattern.STELLAR_WIND -> if (phase < 0.45) "尘埃 遮蔽" to WeatherGlyphKind.DUST else "星风 强烈" to WeatherGlyphKind.DUST
            Pattern.SHOCK -> "激波 活跃" to WeatherGlyphKind.SHOCK
            Pattern.PULSAR -> "脉冲星风" to WeatherGlyphKind.SHOCK
            Pattern.MAGNETAR -> when {
                prob == null -> "监测中" to WeatherGlyphKind.MAGNETAR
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
            Pattern.ROCK_RAIN -> when {
                phase in 0.30..0.58 -> "岩雨" to WeatherGlyphKind.RAIN
                phase in 0.58..0.82 -> "岩浆海" to WeatherGlyphKind.LAVA
                else -> "超音速风" to WeatherGlyphKind.DUST
            }
            Pattern.NOVA -> "低态观测中" to WeatherGlyphKind.SUN
            Pattern.GALAXY -> if (phase in 0.25..0.75) "银道面活跃" to WeatherGlyphKind.SUN else "银道面宁静" to WeatherGlyphKind.CLOUD
            Pattern.ICE -> if (phase in 0.35..0.65) "冰面升温" to WeatherGlyphKind.SUN else "冰面低温" to WeatherGlyphKind.SNOW
            Pattern.ASTEROID -> when {
                phase in 0.30..0.48 -> "颗粒弹射" to WeatherGlyphKind.DUST
                phase < 0.5 -> "昼面 热循环" to WeatherGlyphKind.SUN
                else -> "夜面 深寒" to WeatherGlyphKind.MOON
            }
            Pattern.WHITE_DWARF -> "炽热 稳态" to WeatherGlyphKind.SUN
            Pattern.BROWN_DWARF -> when {
                phase in 0.30..0.55 -> "变云 亮斑" to WeatherGlyphKind.CLOUD
                phase in 0.55..0.80 -> "硅酸盐 云带" to WeatherGlyphKind.CLOUD
                else -> "变云 暗带" to WeatherGlyphKind.CLOUD
            }
            Pattern.PROBE -> if (phase < 0.5) "遮阳板 热侧" to WeatherGlyphKind.SUN else "深空 冷侧" to WeatherGlyphKind.MOON
            Pattern.HABITABLE -> when {
                phase in 0.30..0.65 -> "晨昏 风暴" to WeatherGlyphKind.CLOUD
                phase < 0.30 -> "昼侧 云雨" to WeatherGlyphKind.RAIN
                else -> "夜面 冰晶" to WeatherGlyphKind.SNOW
            }
            Pattern.BARE_ROCK -> if (phase < 0.5) "昼面 灼热" to WeatherGlyphKind.SUN else "夜面 冷阱" to WeatherGlyphKind.MOON
            Pattern.HOT_EXO -> if (phase in 0.40..0.70) "金属云 傍晚" to WeatherGlyphKind.DUST else "超速 环流" to WeatherGlyphKind.CLOUD
            Pattern.DEEP_PROBE -> when {
                phase in 0.25..0.60 -> "数据 回传中" to WeatherGlyphKind.SUN
                phase in 0.60..0.85 -> "等离子 微涌" to WeatherGlyphKind.SHOCK
                else -> "静默 巡航" to WeatherGlyphKind.MOON
            }
            Pattern.SILENT_PROBE -> when {
                phase in 0.30..0.60 -> "余热 缓降" to WeatherGlyphKind.SUN
                phase in 0.60..0.85 -> "热辐 微推" to WeatherGlyphKind.DUST
                else -> "静默 漂航" to WeatherGlyphKind.MOON
            }
        }

    /**
     * 特殊天体按类别生成生活建议：同一类别共用一套逻辑，
     * 文案保留该类天体真实的物理特征，但以观景、穿搭、行程等
     * 生活/旅行口吻表达，不出现装备、平台或科考作业词汇。
     */
    private fun specialAdvice(profile: Profile, condition: String, hasProbability: Boolean = false): List<LifeAdvice> {
        val isProb = profile.forecastKind == "PROBABILITY" && hasProbability
        val wind = profile.windText
        return when (profile.pattern) {
            Pattern.FLARE, Pattern.QUASAR, Pattern.XRAY_BINARY -> listOf(
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, condition,
                    if (isProb) "活动概率低谷期画质最好，出发前先看今日提示。" else "活动平稳期观景最清晰，错开活跃时段。"),
                LifeAdvice("强光避让", "shield", AdviceIcon.SHIELD, "吸积区光变剧烈",
                    "远距离观赏，眼睛不直视最亮区域，拍摄加专业减光镜。"),
                LifeAdvice("温差防护", "thermo", AdviceIcon.THERMO, "观景位与住处温差大",
                    "分层穿衣随手增减，长时间驻留备热饮。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "高速外流区域务必绕行，按指引路线前往观景点。"),
                LifeAdvice("行程弹性", "suit", AdviceIcon.SUIT,
                    if (isProb) "活动概率处于波动期" else "周期窗口稳定",
                    "活动增强时果断改期，行程预留备用日。"),
                LifeAdvice("休息节律", "sleep", AdviceIcon.SLEEP, "夜观时间较长",
                    "观景与休息交替进行，感到疲劳立即收工。"),
            )
            Pattern.JET -> listOf(
                LifeAdvice("避开喷流轴", "shield", AdviceIcon.SHIELD, "喷流方向延伸极远",
                    "观景点选在喷流轴侧向，绝不沿喷流方向深入。"),
                LifeAdvice("周期窗口", "observe", AdviceIcon.OBSERVE, "喷流朝向按周期进动",
                    "朝向变化前后的对比最壮观，提前查好相位再出发。"),
                LifeAdvice("温差防护", "thermo", AdviceIcon.THERMO, "本征温度极端",
                    "观景位冷暖差异大，分层穿衣随手增减。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "高速外流时段站稳扶好，随身物品收进背包。"),
                LifeAdvice("行程弹性", "suit", AdviceIcon.SUIT, "进动周期较长",
                    "行程别排太满，留出等待窗口的余量。"),
                LifeAdvice("休息节律", "sleep", AdviceIcon.SLEEP, "观景耗时较长",
                    "分段观景勤休息，避免长时间连续熬夜。"),
            )
            Pattern.MAGNETAR -> listOf(
                LifeAdvice("磁场极强", "shield", AdviceIcon.SHIELD, "磁场约为地球的十万亿倍",
                    "手表、银行卡与磁条卡片放远些，观看保持安全距离。"),
                LifeAdvice("耀发预警", "storm", AdviceIcon.STORM, condition,
                    if (isProb) "巨耀发预警时段取消观景，等警戒解除再出门。" else "暴发活跃期减少户外停留。"),
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE,
                    if (isProb) "今日活动概率波动明显" else "磁层状态按周期变化",
                    "安静期观赏最安心，出发前核对今日提示。"),
                LifeAdvice("温差防护", "thermo", AdviceIcon.THERMO, "观景位与住处温差大",
                    "分层穿衣，感到寒冷及时回到室内。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "磁层扰动强烈时缩短停留，感觉异常立即返回住处。"),
                LifeAdvice("休息节律", "sleep", AdviceIcon.SLEEP, "警戒期神经紧绷",
                    "观景与休息交替，保证充足睡眠再出行。"),
            )
            Pattern.SHOCK, Pattern.NOVA -> listOf(
                LifeAdvice("保持距离", "shield", AdviceIcon.SHIELD, condition,
                    "壳层物质持续外扩，在安全距离外观赏，不追逐前沿位置。"),
                LifeAdvice("爆发窗口", "observe", AdviceIcon.OBSERVE, "亮度随爆发节律起伏",
                    "爆发期亮度骤增，白天也可能可见，提前选好观测点。"),
                LifeAdvice("强光防护", "sun", AdviceIcon.SUN, "亮度瞬时升高",
                    "观赏备减光镜，避免长时间直视亮区。"),
                LifeAdvice("温差防护", "thermo", AdviceIcon.THERMO, "观景位温差大",
                    "夜间观景寒冷，保暖衣物与热饮备齐。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "外流方向气流猛烈，观景选侧向安全点。"),
                LifeAdvice("休息节律", "sleep", AdviceIcon.SLEEP, "观景常到深夜",
                    "分段观景勤休息，白天记得补觉。"),
            )
            Pattern.PULSAR -> listOf(
                LifeAdvice("观赏闪烁", "observe", AdviceIcon.OBSERVE, "脉冲周期高度稳定",
                    "周期性闪烁是最佳看点，找固定机位慢慢看。"),
                LifeAdvice("强光防护", "sun", AdviceIcon.SUN, "亮区瞬闪",
                    "不直视闪烁最强的时刻，拍摄用短曝光。"),
                LifeAdvice("高能区绕行", "shield", AdviceIcon.SHIELD, "脉冲扇区活动强",
                    "按标示路线观景，高能扇区务必绕行。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "星风区域气流猛烈，观景选侧向并站稳。"),
                LifeAdvice("保暖着装", "thermo", AdviceIcon.THERMO, "观景位夜间寒冷",
                    "长曝光耗时久，保暖衣物与热饮备齐。"),
                LifeAdvice("休息节律", "sleep", AdviceIcon.SLEEP, "守候闪烁耗时",
                    "定好闹钟分段观赏，避免通宵疲劳。"),
            )
            Pattern.STELLAR_WIND -> listOf(
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, condition,
                    "尘埃遮蔽转薄时色泽最动人，选窗口期出行。"),
                LifeAdvice("尘埃防护", "dust", AdviceIcon.DUST, "星周尘埃飘散",
                    "防尘眼镜与头巾备好，归来及时清理衣物。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "星风强劲时段收好随身物品，远离开阔高地。"),
                LifeAdvice("亮度变化", "sun", AdviceIcon.SUN, "表面亮度与颜色缓慢变化",
                    "颜色转亮转红时活动增强，缩短户外停留时间。"),
                LifeAdvice("保暖着装", "thermo", AdviceIcon.THERMO, "观景位夜间寒冷",
                    "分层穿衣随手增减，护住耳朵与手指。"),
                LifeAdvice("休息节律", "sleep", AdviceIcon.SLEEP, "守候窗口耗时",
                    "分段观景勤休息，避免长时间连续守候。"),
            )
            Pattern.TITAN -> listOf(
                LifeAdvice("甲烷雨防滑", "water", AdviceIcon.WATER, condition,
                    "甲烷雨来时地面湿滑，备防滑鞋并避开低洼积水。"),
                LifeAdvice("防寒穿搭", "thermo", AdviceIcon.THERMO, "表面严寒",
                    "全套防寒衣物穿足，户外停留宜短。"),
                LifeAdvice("橙霾能见", "dust", AdviceIcon.DUST, "橙色霾层浓重",
                    "能见度低，步行沿步道行走并携带照明。"),
                LifeAdvice("仰望土星", "observe", AdviceIcon.OBSERVE, "霾层散开时土星最清晰",
                    "选霾弱的窗口观景与拍照，色彩层次最丰富。"),
                LifeAdvice("步幅放稳", "pulse", AdviceIcon.PULSE, "重力小、大气浓",
                    "步伐放稳放慢，跳跃极易失控，别追跑打闹。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "一昼夜约 16 个地球日",
                    "按钟点作息，用遮光与照明配合调节节律。"),
            )
            Pattern.VOLCANO -> listOf(
                LifeAdvice("羽流避让", "shield", AdviceIcon.SHIELD, condition,
                    "羽流喷发方向务必远离，只在划定观景区域内停留。"),
                LifeAdvice("火山灰防护", "dust", AdviceIcon.DUST, "硫系灰尘弥漫",
                    "口罩与防尘镜备好，归来及时清理衣物。"),
                LifeAdvice("气味刺鼻", "pulse", AdviceIcon.PULSE, "二氧化硫气味明显",
                    "闻到浓烈气味立即转移到上风向休息。"),
                LifeAdvice("防寒穿搭", "thermo", AdviceIcon.THERMO, "表面严寒",
                    "远离热点也依旧寒冷，观景时穿足衣物。"),
                LifeAdvice("夜观火山光", "observe", AdviceIcon.OBSERVE, "夜面火山光如灯串",
                    "远距离观赏最安全，夜拍备好稳固支架。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "喷发节律按周期起伏",
                    "观景与休息交替安排，保证睡眠充足。"),
            )
            Pattern.GEYSER -> listOf(
                LifeAdvice("观赏喷泉", "observe", AdviceIcon.OBSERVE, condition,
                    "喷泉增强期最壮观，选下风向安全距离观赏。"),
                LifeAdvice("湿滑路面", "water", AdviceIcon.WATER, "水汽凝华结霜",
                    "步道结霜易滑，穿防滑鞋并扶稳栏杆。"),
                LifeAdvice("极寒保暖", "thermo", AdviceIcon.THERMO, "表面严寒",
                    "防寒衣物穿足，随身物件贴身保暖存放。"),
                LifeAdvice("裂隙避开", "shield", AdviceIcon.SHIELD, "冰壳裂隙遍布",
                    "只在开放步道活动，绝不跨过警示线。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "喷发气流强劲时段远离喷口，改在室内观景。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "喷泉节律按周期变化",
                    "选喷发窗口出行，其余时段安心休整。"),
            )
            Pattern.IRON_RAIN -> listOf(
                LifeAdvice("傍晚铁雨", "shield", AdviceIcon.SHIELD, condition,
                    "铁雨时段留在遮蔽处，结束后再安排户外观景。"),
                LifeAdvice("高温防暑", "thermo", AdviceIcon.THERMO, "昼侧酷热难当",
                    "昼侧活动以短时为宜，补水与降温并重。"),
                LifeAdvice("晨昏出行", "observe", AdviceIcon.OBSERVE, "晨昏线两侧温差最戏剧化",
                    "观景安排在晨昏带，看金属蒸气在云顶凝成的亮边。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "超速气流时段收好随身物品，观景选背风处。"),
                LifeAdvice("劳逸结合", "pulse", AdviceIcon.PULSE, "昼夜温差巨大",
                    "感到不适立即进入阴凉处休息。"),
                LifeAdvice("行程分日", "suit", AdviceIcon.SUIT, "昼侧与夜侧景观迥异",
                    "分两天分别造访昼侧与夜侧，别一天赶完。"),
            )
            Pattern.LAVA -> listOf(
                LifeAdvice("远离岩浆海", "shield", AdviceIcon.SHIELD, condition,
                    "只在划定安全区观景，绝不靠近岩浆湖边缘。"),
                LifeAdvice("高温防暑", "thermo", AdviceIcon.THERMO, "全天酷热",
                    "补水降温优先，户外停留尽量安排在云遮时段。"),
                LifeAdvice("夜观熔岩光", "observe", AdviceIcon.OBSERVE, "熔岩照亮夜空",
                    "远距离观赏熔岩光与火山云，夜拍备稳固支架。"),
                LifeAdvice("地面不稳", "suit", AdviceIcon.SUIT, "地表持续变形",
                    "沿稳固步道行走，远离冒气的裂缝。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "热对流风猛烈时取消观景，改期出行。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "高温环境下易疲劳",
                    "观景与休息交替，保证睡眠环境凉爽。"),
            )
            Pattern.ROCK_RAIN -> listOf(
                LifeAdvice("岩雨避让", "shield", AdviceIcon.SHIELD, condition,
                    "岩雨时段留在遮蔽处，避开低洼与迎风坡面，等岩雨减弱再外出。"),
                LifeAdvice("高温防护", "thermo", AdviceIcon.THERMO, "昼侧高温炽热",
                    "昼侧活动尽量缩短，补足饮水并选择阴凉处休整。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "超音速风时段取消户外安排，固定好随身物品并远离陡坎。"),
                LifeAdvice("岩浆远观", "observe", AdviceIcon.OBSERVE, "岩浆洋反照醒目",
                    "选稳固高处远距离观赏岩浆海，不靠近发光的裂隙与熔岩边缘。"),
                LifeAdvice("行程弹性", "suit", AdviceIcon.SUIT, "天气按短周期快速变化",
                    "行程按短周期留出弹性，岩雨或强风窗口结束后再出门。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "短周期节律紧凑",
                    "把休息与外出错开高温与岩雨时段，保持体力。"),
            )
            Pattern.GALAXY -> listOf(
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, condition,
                    "银道面活跃期星云与亮星最密集，选晴天窗口出行。"),
                LifeAdvice("尘埃带留意", "dust", AdviceIcon.DUST, "银道面尘埃带遮挡视线",
                    "不同方位观景差异大，提前选好观测点。"),
                LifeAdvice("结伴出行", "shield", AdviceIcon.SHIELD, "深空观景路途较远",
                    "结伴并告知行程，遵守观景台的安全提示。"),
                LifeAdvice("夜间保暖", "thermo", AdviceIcon.THERMO, "深空夜晚寒冷",
                    "长曝光耗时长，保暖衣物与热饮备齐。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "高空气流平稳时段适合架设望远镜，起风即收。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "观星常熬夜",
                    "白天补觉，避免连续熬夜观星。"),
            )
            Pattern.ICE -> listOf(
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, condition,
                    "冰面升温期反照柔和，适合徒步与拍照。"),
                LifeAdvice("融滑留意", "water", AdviceIcon.WATER, "升温期表层霜体松动",
                    "避开坡脚与融区，行进选坚实冰面。"),
                LifeAdvice("极寒保暖", "thermo", AdviceIcon.THERMO, "夜间重回严寒",
                    "分层保暖随身增减，护住耳朵与手指。"),
                LifeAdvice("裂隙避开", "shield", AdviceIcon.SHIELD, "冰面裂隙难辨",
                    "沿开放步道行走，不擅自离队探路。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "尘气流起时停下护住口鼻，等其减弱再走。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "自转仅约 9 小时",
                    "昼夜短而频繁，作息按钟点别跟着天光走。"),
            )
            Pattern.ASTEROID -> listOf(
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, condition,
                    "昼面光照均匀时地形对比最清楚，选窗口期出行。"),
                LifeAdvice("颗粒留意", "dust", AdviceIcon.DUST, "微重力颗粒弹射",
                    "弹射多发于午后，护住目镜与松散随身物。"),
                LifeAdvice("昼夜温差", "thermo", AdviceIcon.THERMO, "4 小时昼夜摆动逾百摄氏度",
                    "随自转快速增减衣物，护住指尖与耳廓。"),
                LifeAdvice("微重行走", "pulse", AdviceIcon.PULSE, "逃逸速度极低",
                    "步伐放轻，跳跃即可脱离表面，务必系留。"),
                LifeAdvice("行程弹性", "suit", AdviceIcon.SUIT, "白昼热疲劳剥落",
                    "行程按 4 小时昼夜规划，避开弹射高峰。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "一天仅 4.3 小时",
                    "按钟点作息，别跟着 4 小时的天光走。"),
            )
            Pattern.WHITE_DWARF -> listOf(
                LifeAdvice("远距观赏", "observe", AdviceIcon.OBSERVE, condition,
                    "小而极亮，选长焦机位远距离观赏最安全。"),
                LifeAdvice("强光防护", "sun", AdviceIcon.SUN, "紫外与可见光过强",
                    "观测全程戴专业减光镜，不直视星点。"),
                LifeAdvice("高能绕行", "shield", AdviceIcon.SHIELD, "高温白矮星辐射强",
                    "按标示路线观景，贴近轨道务必绕行。"),
                LifeAdvice("温差防护", "thermo", AdviceIcon.THERMO, "平台与环境温差大",
                    "分层穿衣随手增减，长时间驻留备热饮。"),
                LifeAdvice("行程弹性", "suit", AdviceIcon.SUIT, "稳态无周期起伏",
                    "全天皆可观测，行程按自身节奏安排。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "长时间曝光耗时",
                    "分段观测勤休息，避免长时间熬夜。"),
            )
            Pattern.BROWN_DWARF -> listOf(
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, condition,
                    "亮斑转至正面时云形最丰富，选窗口期出行。"),
                LifeAdvice("亮度变化", "sun", AdviceIcon.SUN, "光变 7–11%",
                    "亮度随自转起伏，拍摄预留多组曝光。"),
                LifeAdvice("云尘颗粒", "dust", AdviceIcon.DUST, "硅酸盐云颗粒",
                    "云尘弥漫时段收好光学设备，归来即清理。"),
                LifeAdvice("风场留意", "wind", AdviceIcon.WIND, wind,
                    "云带环流强劲时段站稳扶好，远离开阔高地。"),
                LifeAdvice("温差防护", "thermo", AdviceIcon.THERMO, "云层厚薄引起波动",
                    "分层穿衣随手增减，感到寒冷及时回到住处。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "一天约 5.3 小时",
                    "昼夜短而频繁，作息按钟点别跟着天光走。"),
            )
            Pattern.PROBE -> listOf(
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, condition,
                    "平台背阳面观景最稳，避开太阳直晒时段。"),
                LifeAdvice("热侧防护", "sun", AdviceIcon.SUN, "热侧 300 K",
                    "热侧时段减少户外停留，补足饮水。"),
                LifeAdvice("深空保暖", "thermo", AdviceIcon.THERMO, "冷侧 40 K",
                    "冷侧全防寒衣物穿足，护住指尖与面罩。"),
                LifeAdvice("冷凝湿滑", "water", AdviceIcon.WATER, "结构表面冷凝",
                    "扶手与步道结霜易滑，穿防滑鞋扶稳再走。"),
                LifeAdvice("行程弹性", "suit", AdviceIcon.SUIT, "6 个月晕轨道节律",
                    "行程按轨道节律预留余量，别排太满。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "深空昼夜模糊",
                    "按钟点作息，用遮光与照明调节节律。"),
            )
            Pattern.HABITABLE -> listOf(
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, condition,
                    "晨昏带云形与色彩层次最丰富，选窗口期出行。"),
                LifeAdvice("晨昏风暴", "storm", AdviceIcon.STORM, condition,
                    "晨昏带风暴强劲时段收好随身物品，远离开阔高地。"),
                LifeAdvice("昼夜温差", "thermo", AdviceIcon.THERMO, "昼夜温差按大气再分配",
                    "分层穿衣随手增减，夜间备足保暖。"),
                LifeAdvice("耀发留意", "sun", AdviceIcon.SUN, "M 矮星耀发风险",
                    "耀发预警时段取消户外观景，等解除再出门。"),
                LifeAdvice("行程弹性", "suit", AdviceIcon.SUIT, "轨道周期较长",
                    "行程按轨道节律预留余量，别按地球昼夜排。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "异星昼夜错位",
                    "按钟点作息，用照明配合调节节律。"),
            )
            Pattern.BARE_ROCK -> listOf(
                LifeAdvice("昼面避晒", "sun", AdviceIcon.SUN, "昼面 灼热",
                    "昼面活动以短时为宜，补水与降温并重。"),
                LifeAdvice("夜面保暖", "thermo", AdviceIcon.THERMO, "夜面 辐射冷却",
                    "夜面严寒，全防寒衣物穿足再出门。"),
                LifeAdvice("辐射防护", "shield", AdviceIcon.SHIELD, "无大气遮挡",
                    "恒星辐射无遮挡，防护装备全程佩戴。"),
                LifeAdvice("微尘留意", "dust", AdviceIcon.DUST, "静电微尘",
                    "静电扬尘易附着设备，归来及时清理。"),
                LifeAdvice("行程弹性", "suit", AdviceIcon.SUIT, "昼夜温差极大",
                    "行程按昼热夜寒分日安排，别硬赶。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "短周期昼夜",
                    "按钟点作息，别跟着短周期天光走。"),
            )
            Pattern.HOT_EXO -> listOf(
                LifeAdvice("晨昏观景", "observe", AdviceIcon.OBSERVE, condition,
                    "晨昏带金属云色边最壮观，选相位窗口出行。"),
                LifeAdvice("金属云防护", "shield", AdviceIcon.SHIELD, "金属云 凝结",
                    "凝结时段留在遮蔽处，结束后再观景。"),
                LifeAdvice("超速风", "wind", AdviceIcon.WIND, wind,
                    "超速环流时段站稳扶好，收好随身物品。"),
                LifeAdvice("高温防暑", "thermo", AdviceIcon.THERMO, "昼侧酷热",
                    "昼侧活动尽量缩短，补水与降温并重。"),
                LifeAdvice("行程分日", "suit", AdviceIcon.SUIT, "昼侧与夜侧景观迥异",
                    "分两天分别造访昼侧与夜侧，别一天赶完。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "潮汐锁定无昼夜轮换",
                    "按钟点作息，别跟着固定天光走。"),
            )
            Pattern.DEEP_PROBE -> listOf(
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, condition,
                    "回传数据期间影像最清晰，选窗口期出行。"),
                LifeAdvice("射线留意", "shield", AdviceIcon.SHIELD, "星系宇宙射线",
                    "高能射线无大气遮挡，防护装备全程佩戴。"),
                LifeAdvice("深空保暖", "thermo", AdviceIcon.THERMO, "平台电力有限",
                    "户外停留宜短，分层保暖随身增减。"),
                LifeAdvice("信号时长", "pulse", AdviceIcon.PULSE, "单程光行时以小时计",
                    "与住处约定联络窗口，错峰等待回音。"),
                LifeAdvice("行程弹性", "suit", AdviceIcon.SUIT, "巡航按年计",
                    "行程按巡航节律预留余量，别排太满。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "深空昼夜模糊",
                    "按钟点作息，用照明配合调节节律。"),
            )
            Pattern.SILENT_PROBE -> listOf(
                LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, condition,
                    "静默漂航期观感最完整，选向阳窗口出行。"),
                LifeAdvice("余热缓降", "thermo", AdviceIcon.THERMO, "RTG 余温逐年缓降",
                    "贴近热源处仍有余温，其余区域全防寒。"),
                LifeAdvice("微尘留意", "dust", AdviceIcon.DUST, "星际微尘",
                    "高速巡航下微尘撞击不可见，护好随身物。"),
                LifeAdvice("热辐微推", "sun", AdviceIcon.SUN, "热辐射反冲",
                    "方向固定的微小推力，观景位按指引保持。"),
                LifeAdvice("行程弹性", "suit", AdviceIcon.SUIT, "漂航以万年计",
                    "行程按巡航节律预留余量，别排太满。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "深空昼夜模糊",
                    "按钟点作息，用照明配合调节节律。"),
            )
        }
    }
}
