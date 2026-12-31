package com.xinghou.core.domain.climate

import com.xinghou.core.domain.astronomy.AstronomyEngine
import com.xinghou.core.domain.astronomy.AstronomySnapshot
import com.xinghou.core.model.AlertInput
import com.xinghou.core.model.AtmosphericMetrics
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import com.xinghou.core.model.DayActual
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.WeatherAlert
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val SIGMA = 5.670374419e-8
private const val S0 = 1361.0
private const val DEG = PI / 180.0
private const val MARS_YEAR_ANCHOR_MS = 1612656000000L

/** 火星 v0.6 校准参数（data/processed/mars_model_params.json，16 个有效 MEDA sol）。 */
private object MarsParams {
    const val ALBEDO = 0.455
    const val K_SOIL = 0.0443
    const val H_SENS = 6.69
    const val EPS0 = 0.51
    const val EPS_DUST = 0.0876
    const val TAU_AIR_H = 0.538
    const val TDEEP0 = 210.2
    const val TDEEP_SLOPE = 0.0249
    const val TAU0 = 0.42
    const val RHO_C = 1.2e6
}

private object AirlessParams {
    const val MOON_ALBEDO = 0.12
    const val MOON_INERTIA = 55.0
    const val MOON_RHO_C = 1.1e6
    const val MOON_EMISSIVITY = 0.95
    const val MERCURY_ALBEDO = 0.10
    const val MERCURY_INERTIA = 45.0
    const val MERCURY_RHO_C = 1.0e6
    const val MERCURY_EMISSIVITY = 0.95
}

/** Hayne et al. 2017 温度依赖月壤参数（docs/04 已收录口径）。 */
private object MoonHayne {
    const val K_C = 7.4e-4
    const val CHI = 2.5
    const val RHO0 = 1100.0
    const val DRHO = 700.0
    const val T_REF = 350.0
    const val CP = 1170.0
}

private fun moonKT(tK: Double): Double = MoonHayne.K_C * (1.0 + MoonHayne.CHI * (tK / MoonHayne.T_REF).pow(3))

private fun moonRhoT(tK: Double): Double =
    MoonHayne.RHO0 + MoonHayne.DRHO * min(1.0, (tK / MoonHayne.T_REF).pow(3))

private val VENUS_ALT_KM = doubleArrayOf(0.0, 5.0, 10.0, 15.0, 20.0, 25.0, 30.0, 35.0, 40.0, 45.0, 50.0, 55.0, 60.0, 65.0, 70.0)
private val VENUS_TEMP_K = doubleArrayOf(737.0, 697.0, 658.0, 621.0, 581.0, 539.0, 497.0, 455.0, 418.0, 385.0, 350.0, 302.0, 263.0, 243.0, 230.0)

data class WeatherSnapshot(
    val temperatureC: Int,
    val highC: Int,
    val lowC: Int,
    val hourly: List<HourlyPoint>,
    val forecast: List<ForecastDay>,
    val forecast15: List<ForecastDay>,
    val condition: String,
    val nightCondition: String,
    val glyph: WeatherGlyphKind,
    val nightGlyph: WeatherGlyphKind,
    val astronomy: AstronomySnapshot,
    val sunriseSunsetText: String? = null,
    val pillText: String? = null,
    val pillKind: PillKind? = null,
    val dustTau: Double? = null,
    val yesterday: DayActual? = null,
    val metrics: AtmosphericMetrics = AtmosphericMetrics(),
    val wind: WindInfo? = null,
    val alertInput: AlertInput? = null,
    val alerts: List<WeatherAlert> = emptyList(),
)

/**
 * 离线气候引擎：根据点位气候参数与 UTC 时刻，使用同一条物理曲线生成
 * 当前温度、日高低温、逐时与 15 日序列，保证界面各读数彼此一致。
 */
object ClimateEngine {

    private val dateFormatter = DateTimeFormatter.ofPattern("MM/dd").withZone(ZoneId.systemDefault())
    private val weekdayNames = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun compute(spec: ClimateSpec, epochMillis: Long): WeatherSnapshot {
        val raw = computeRaw(spec, epochMillis)
        return AtmosphericEnricher.enrich(spec, epochMillis, raw) { t -> computeRaw(spec, t) }
    }

    private fun computeRaw(spec: ClimateSpec, epochMillis: Long): WeatherSnapshot {
        val astro = astronomyFor(spec, epochMillis)
        return when (spec.model) {
            ClimateModelKind.MARS -> computeMars(spec, epochMillis, astro)
            ClimateModelKind.MOON -> computeMoon(spec, epochMillis, astro)
            ClimateModelKind.MERCURY -> computeMercury(spec, epochMillis, astro)
            ClimateModelKind.VENUS -> {
                val (vc, vg) = venusCondition(epochMillis, spec.longitudeEastDeg)
                computeConstant(spec, epochMillis, astro, vc, vc, vg)
            }
            ClimateModelKind.GIANT -> computeGiant(spec, epochMillis, astro)
            ClimateModelKind.SUN -> {
                val (sunCond, sunGlyph) = when (spec.bodyId) {
                    "sun_photosphere_corona_1p5" -> "日冕 宁静" to WeatherGlyphKind.SUN
                    "sun_umbra_example" -> "黑子 本影" to WeatherGlyphKind.SUN
                    "sun_corona_active_example" -> "活动区 日冕" to WeatherGlyphKind.FLARE
                    "sun_core_center" -> "核心 高能" to WeatherGlyphKind.FLARE
                    else -> "光球 活跃" to WeatherGlyphKind.SUN
                }
                computeConstant(spec, epochMillis, astro, sunCond, sunCond, sunGlyph)
            }
            ClimateModelKind.EARTH -> computeEarth(spec, epochMillis, astro)
            ClimateModelKind.DEEP_SEA -> computeDeepSea(epochMillis, astro)
            ClimateModelKind.PLUTO -> computePluto(spec, epochMillis, astro)
            ClimateModelKind.EXOPLANET -> computeExoplanet(spec, epochMillis, astro)
            ClimateModelKind.EQUILIBRIUM -> computeEquilibrium(spec, epochMillis, astro)
        }
    }

    private fun astronomyFor(spec: ClimateSpec, epochMillis: Long): AstronomySnapshot = when (spec.model) {
        ClimateModelKind.MARS -> AstronomyEngine.mars24(epochMillis, spec.latitudeDeg, spec.longitudeEastDeg)
        ClimateModelKind.MOON -> AstronomyEngine.moonSolar(epochMillis, spec.latitudeDeg, spec.longitudeEastDeg)
        ClimateModelKind.MERCURY -> AstronomyEngine.mercurySolar(epochMillis, spec.longitudeEastDeg)
        ClimateModelKind.EARTH -> AstronomyEngine.earthSolar(epochMillis, spec.latitudeDeg, spec.longitudeEastDeg)
        ClimateModelKind.VENUS -> AstronomyEngine.rotatingBodySolar(epochMillis, 2802.0, retrograde = true)
        ClimateModelKind.GIANT -> {
            val rotation = when (spec.bodyId) {
                "jupiter" -> 9.9259
                "saturn" -> 10.656
                "uranus" -> 17.24
                "neptune" -> 16.11
                else -> 12.0
            }
            AstronomyEngine.rotatingBodySolar(epochMillis, rotation, retrograde = spec.bodyId == "uranus")
        }
        ClimateModelKind.SUN -> AstronomyEngine.rotatingBodySolar(epochMillis, 609.12)
        ClimateModelKind.PLUTO -> AstronomyEngine.rotatingBodySolar(epochMillis, 153.282, retrograde = true)
        ClimateModelKind.DEEP_SEA -> AstronomyEngine.earthSolar(epochMillis, spec.latitudeDeg, spec.longitudeEastDeg)
        ClimateModelKind.EXOPLANET, ClimateModelKind.EQUILIBRIUM -> AstronomyEngine.rotatingBodySolar(epochMillis, 24.0)
    }

    private fun computeMars(spec: ClimateSpec, epochMillis: Long, astro: AstronomySnapshot): WeatherSnapshot {
        val nstep = 48
        val year = marsYear(epochMillis)
        val tau = marsTau(astro.lsDeg, year, spec.tau)
        val solarOffsetMs = AstronomyEngine.marsSolDurationMs()
        val baseCurve = marsCurveK(astro.lsDeg, astro.sunDistanceAu, spec.latitudeDeg, tau, nstep)
        val currentK = samplePeriodic(baseCurve, astro.ltstHours / 24.0)
        val highK = baseCurve.maxOrNull() ?: currentK
        val lowK = baseCurve.minOrNull() ?: currentK

        val decl = (Math.toDegrees(Math.asin(0.42565 * Math.sin(astro.lsDeg * DEG))) + 0.25 * Math.sin(astro.lsDeg * DEG)) * DEG
        val lat = spec.latitudeDeg * DEG
        val hourly = (-1..23).map { k ->
            val tHours = astro.ltstHours + k
            val tempK = samplePeriodic(baseCurve, tHours / 24.0)
            val ha = (tHours - 12.0) * 15.0 * DEG
            val cosz = sin(lat) * sin(decl) + cos(lat) * cos(decl) * cos(ha)
            HourlyPoint(
                timeLabel = hourLabel(k, epochMillis),
                temperatureC = kelvinToCelsius(tempK),
                glyph = marsGlyph(tau, isDay = cosz > 0, lsDeg = astro.lsDeg, latDeg = spec.latitudeDeg),
            )
        }

        val (dayCond, nightCond, dayGlyph, nightGlyph) =
            marsCondition(tau, astro.lsDeg, spec.latitudeDeg)
        val forecast15 = (0 until 15).map { k ->
            val t = epochMillis + k * solarOffsetMs
            val futureAstro = AstronomyEngine.mars24(t, spec.latitudeDeg, spec.longitudeEastDeg)
            val futureYear = marsYear(t)
            val futureTau = marsTau(futureAstro.lsDeg, futureYear, spec.tau)
            val curve = if (k == 0) baseCurve
            else marsCurveK(futureAstro.lsDeg, futureAstro.sunDistanceAu, spec.latitudeDeg, futureTau, nstep)
            val hi = kelvinToCelsius(curve.maxOrNull() ?: currentK)
            val lo = kelvinToCelsius(curve.minOrNull() ?: currentK)
            val (fDayCond, fNightCond, fDayGlyph, fNightGlyph) =
                marsCondition(futureTau, futureAstro.lsDeg, spec.latitudeDeg)
            ForecastDay(
                label = forecastLabel(k, t),
                dateText = forecastDate(t),
                condition = fDayCond,
                glyph = fDayGlyph,
                lowC = lo,
                highC = hi,
                nightCondition = fNightCond,
                nightGlyph = fNightGlyph,
                aqiText = null,
                windText = "西风 7.4 m/s",
            )
        }
        return WeatherSnapshot(
            temperatureC = kelvinToCelsius(currentK),
            highC = kelvinToCelsius(highK),
            lowC = kelvinToCelsius(lowK),
            hourly = hourly,
            forecast = forecast15.take(3),
            forecast15 = forecast15,
            condition = dayCond,
            nightCondition = nightCond,
            glyph = dayGlyph,
            nightGlyph = nightGlyph,
            astronomy = astro,
            sunriseSunsetText = sunriseSunset(astro.declinationDeg, spec.latitudeDeg),
            pillText = marsPill(tau),
            pillKind = if (tau < 0.5) PillKind.VISIBILITY else PillKind.DUST,
            dustTau = tau,
        )
    }

    /** 火星年：以 MY36 Ls=0（2021-02-07T00:00Z）为锚。 */
    fun marsYear(epochMillis: Long): Int {
        val days = (epochMillis - MARS_YEAR_ANCHOR_MS) / 86_400_000.0
        return 36 + kotlin.math.floor(days / 686.98).toInt()
    }

    /** 火星沙尘光学厚度：MEDA 校准基线 + Montabone 2015 沙尘季 + 概率化全球风暴。 */
    fun marsTau(lsDeg: Double, year: Int, baseTau: Double = 0.42): Double {
        val seasonal = 0.25 * exp(-0.5 * (angdiff(lsDeg, 250.0) / 50.0).let { it * it })
        // 全球风暴为概率事件而非固定周期：Zurek & Martin 1993 统计 20 个火星年 9 有 11 无，
        // 且全部发生在 Ls 180–360°（南半球春夏）；按火星年确定性哈希约一半年份发生，
        // 峰值中心取 Ls≈251°（近日点）。
        val storm = if (marsGlobalStormYear(year)) {
            6.8 * exp(-0.5 * (angdiff(lsDeg, 251.0) / 20.0).let { it * it })
        } else {
            0.0
        }
        return (baseTau + seasonal + storm).coerceIn(0.15, 9.0)
    }

    /** 全球风暴年份判定：确定性哈希约一半年份发生，可复现且逐年独立。 */
    fun marsGlobalStormYear(year: Int): Boolean =
        (mix64(year.toLong() * 0x5DEECE66DL + 0x2F84BDL) and 1L) == 0L

    /**
     * 水平能见度经验式：Mie 经验式 V≈3/τ（EMARS 再分析锚点 τ≈0.35→10.2 km），
     * 强风暴段以 MSL 2018 峰值 τ=8.5→2.7 km 兜底；低/中 τ 段不再系统性偏高一个量级。
     */
    fun marsVisibilityKm(tau: Double): Double = max(2.7, 3.5 / max(0.15, tau))

    private fun angdiff(a: Double, b: Double): Double = (a - b + 180.0) % 360.0 - 180.0

    private fun marsPill(tau: Double): String = when {
        tau < 0.5 -> {
            val approx = (marsVisibilityKm(tau) / 5.0).roundToInt() * 5
            "能见度 约 $approx km"
        }
        tau < 1.2 -> "扬尘 2 级"
        tau < 3.0 -> "高尘 3 级"
        else -> "尘暴 能见度 约 ${String.format(java.util.Locale.US, "%.1f", marsVisibilityKm(tau))} km"
    }

    /** 移植 backtest_offline.simulate_mars：1D 地表能量平衡 + 32 层土壤热传导 + 2 m 气温松弛。 */
    fun marsCurveK(lsDeg: Double, rAu: Double, latDeg: Double, tauInput: Double,
                   nstep: Int = 48, spinup: Int = 7, nlayers: Int = 32, depth: Double = 1.2): DoubleArray {
        val dt = 86400.0 / nstep
        val dz = depth / nlayers
        val decl = (Math.toDegrees(Math.asin(0.42565 * Math.sin(lsDeg * DEG))) + 0.25 * Math.sin(lsDeg * DEG)) * DEG
        val lat = latDeg * DEG
        val cosz = DoubleArray(nstep) { i ->
            val h = (i + 0.5) * (24.0 / nstep)
            val ha = (h - 12.0) * 15.0 * DEG
            max(0.0, sin(lat) * sin(decl) + cos(lat) * cos(decl) * cos(ha))
        }
        val sToa = DoubleArray(nstep) { S0 / (rAu * rAu) * cosz[it] }
        val fDay = sToa.average()
        val tau = tauInput.coerceIn(0.05, 9.0)
        val tDeep = max(130.0, min(280.0, MarsParams.TDEEP0 + MarsParams.TDEEP_SLOPE * (fDay - 120.0)))
        // 高尘时向下长波发射率封顶 0.70（低于地表 0.95），避免非物理温室失控；仅 tau > ~2.2 生效。
        val epsAtm = max(0.0, min(0.70, MarsParams.EPS0 + MarsParams.EPS_DUST * tau))
        val k = MarsParams.K_SOIL
        val cond = k / (dz / 2.0)
        val alpha = k / MarsParams.RHO_C
        val nsub = max(1, kotlin.math.ceil(alpha * dt / dz / dz / 0.4).toInt())
        val dts = dt / nsub
        val relax = 1.0 - exp(-dt / (MarsParams.TAU_AIR_H * 3600.0))
        val soil = DoubleArray(nlayers) { tDeep }
        var ts = tDeep
        var ta = tDeep
        val out = DoubleArray(nstep)
        for (step in 0 until nstep * (spinup + 1)) {
            val i = step % nstep
            val trans = 0.25 + 0.75 * exp(-tau / max(cosz[i], 0.05))
            val fSolar = (1.0 - MarsParams.ALBEDO) * sToa[i] * trans
            repeat(3) {
                val f = fSolar - 0.95 * SIGMA * ts * ts * ts * ts +
                    epsAtm * SIGMA * ta * ta * ta * ta + MarsParams.H_SENS * (ta - ts) - cond * (ts - soil[0])
                val df = -4.0 * 0.95 * SIGMA * ts * ts * ts - MarsParams.H_SENS - cond
                ts = max(40.0, min(450.0, ts - f / df))
            }
            ta += (ts - ta) * relax
            repeat(nsub) {
                val g = cond * (ts - soil[0])
                val next = soil.copyOf()
                next[0] = soil[0] + dts * (g + k * (soil[1] - soil[0]) / dz) / (MarsParams.RHO_C * dz)
                for (j in 1 until nlayers - 1) {
                    next[j] = soil[j] + dts * alpha * (soil[j + 1] - 2 * soil[j] + soil[j - 1]) / (dz * dz)
                }
                next[nlayers - 1] = tDeep
                System.arraycopy(next, 0, soil, 0, nlayers)
            }
            if (step >= nstep * spinup) out[i] = ta
        }
        return out
    }

    /**
     * 火星天气分型：沙尘按 τ 分级；低尘季按季节/纬度出现极区 CO₂ 霜、极冠云与远日点水冰云带（ACB）。
     * 沙尘优先，避免尘暴季被云/霜覆盖。
     */
    private fun marsCondition(tau: Double, lsDeg: Double, latDeg: Double): Quadruple = when {
        tau >= 3.0 -> Quadruple("尘暴", "尘暴", WeatherGlyphKind.DUST, WeatherGlyphKind.DUST)
        tau >= 1.2 -> Quadruple("高尘", "高尘", WeatherGlyphKind.DUST, WeatherGlyphKind.DUST)
        // 极区冬季霜与极冠云为局地现象，不被全球平均 τ 的轻度扬尘掩盖；强尘（≥1.2）仍优先。
        marsPolarFrost(lsDeg, latDeg) ->
            Quadruple("CO₂ 霜", "CO₂ 霜", WeatherGlyphKind.SNOW, WeatherGlyphKind.SNOW)
        marsPolarHood(lsDeg, latDeg) ->
            Quadruple("极冠云", "极冠云", WeatherGlyphKind.CLOUD, WeatherGlyphKind.CLOUD)
        tau >= 0.5 -> Quadruple("扬尘", "扬尘", WeatherGlyphKind.DUST, WeatherGlyphKind.DUST)
        marsAphelionCloudBelt(lsDeg, latDeg) ->
            Quadruple("水冰云", "水冰云", WeatherGlyphKind.CLOUD, WeatherGlyphKind.CLOUD)
        else -> Quadruple("晴", "晴 低温", WeatherGlyphKind.SUN, WeatherGlyphKind.MOON)
    }

    private fun marsPolarFrost(lsDeg: Double, latDeg: Double): Boolean {
        val northWinter = latDeg >= 55.0 && lsDeg >= 190.0 && lsDeg <= 330.0
        val southWinter = latDeg <= -55.0 && (lsDeg >= 10.0 && lsDeg <= 150.0)
        return northWinter || southWinter
    }

    private fun marsPolarHood(lsDeg: Double, latDeg: Double): Boolean {
        val north = latDeg >= 45.0 && lsDeg >= 150.0 && lsDeg < 190.0
        val south = latDeg <= -45.0 && (lsDeg >= 330.0 || lsDeg <= 10.0)
        return north || south
    }

    /** 远日点水冰云带：赤道至北纬约 30° 在 Ls 40°–145° 形成，低尘时最清晰。 */
    private fun marsAphelionCloudBelt(lsDeg: Double, latDeg: Double): Boolean =
        latDeg in -10.0..30.0 && lsDeg in 40.0..145.0

    private fun marsGlyph(tau: Double, isDay: Boolean, lsDeg: Double, latDeg: Double): WeatherGlyphKind {
        if (tau >= 0.5) return WeatherGlyphKind.DUST
        val cond = marsCondition(tau, lsDeg, latDeg)
        return when (cond.dayGlyph) {
            WeatherGlyphKind.CLOUD, WeatherGlyphKind.SNOW -> cond.dayGlyph
            else -> if (isDay) WeatherGlyphKind.SUN else WeatherGlyphKind.MOON
        }
    }

    /** SplitMix64 混淆：槽位/日期/位置混合，避免线性等差锯齿导致的“固定周期感”。 */
    private fun mix64(value: Long): Long {
        var z = value + 0x9E3779B97F4A7C15UL.toLong()
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9UL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBUL.toLong()
        return z xor (z ushr 31)
    }

    private fun roll100(vararg parts: Long): Int {
        var h = 0L
        for (part in parts) h = mix64(h xor part)
        return ((h ushr 33).toInt() and 0x7FFF) % 100
    }

    /**
     * 金星条件由 12 小时确定性槽位哈希驱动：以硫酸云为底色，
     * 罕发放电迹象（真实闪电证据仍有争议：Akatsuki 光学观测零检出，仅电磁探测支持；
     * 按 Lorenz et al. 2019 口径作 ≤5% 低概率呈现）与云顶超旋条纹。
     */
    private fun venusCondition(epochMillis: Long, longitudeEastDeg: Double): Pair<String, WeatherGlyphKind> {
        val slot = Math.floorDiv(epochMillis, 12L * 3_600_000L)
        val roll = roll100(slot, 0x56454E5553L, Math.round(longitudeEastDeg).toLong())
        return when {
            roll < 5 -> "硫酸云 放电迹象" to WeatherGlyphKind.CLOUD
            roll < 40 -> "硫酸云 超旋" to WeatherGlyphKind.CLOUD
            else -> "硫酸云" to WeatherGlyphKind.CLOUD
        }
    }

    private fun computeMoon(spec: ClimateSpec, epochMillis: Long, astro: AstronomySnapshot): WeatherSnapshot {
        val curve = airlessCurveK("moon", spec.latitudeDeg, nstep = 120, cycles = 4)
        return airlessSnapshot(spec, epochMillis, astro, curve, "晴 无大气", "晴 月夜", "日照 无云", "月夜 无云", windText = "无风")
    }

    private fun computeMercury(spec: ClimateSpec, epochMillis: Long, astro: AstronomySnapshot): WeatherSnapshot {
        val curve = airlessCurveK("mercury", spec.latitudeDeg, nstep = 360, cycles = 4)
        // 水星曲线按轨道平近点角 M 索引；astro.lsDeg 复用为 M（度）。
        val phase = (astro.lsDeg + spec.longitudeEastDeg / 1.5) / 360.0
        return airlessSnapshot(spec, epochMillis, astro, curve, "晴 酷热", "晴 极夜", "日照 无云", "黑夜 无云", phase, windText = "无风")
    }

    /** 可登陆系外岩石行星：参考温度（Teq A=0.3 + 地球式温室 33 K）叠加当地昼夜/轨道变化。 */
    private fun computeExoplanet(spec: ClimateSpec, epochMillis: Long, astro: AstronomySnapshot): WeatherSnapshot {
        val mean = spec.referenceTempK
        val lat = spec.latitudeDeg * DEG
        val amp = if (spec.tidallyLocked) spec.dayNightAmpK else max(spec.dayNightAmpK, 0.5)
        val period = max(spec.orbitalPeriodDays, 0.5)
        val condition = when {
            mean >= 273.0 -> "晴 温和"
            mean >= 255.0 -> "晴 微寒"
            else -> "晴 寒冷"
        }
        val nightCondition = if (mean >= 273.0) "晴 夜" else "晴 寒夜"
        val glyph = WeatherGlyphKind.CLOUD_SUN
        val nightGlyph = WeatherGlyphKind.MOON

        if (spec.tidallyLocked) {
            val lockedOffset = amp * cos(lat) * cos(spec.longitudeEastDeg * DEG)
            val baseK = mean + lockedOffset
            val currentK = baseK
            val hourly = (-1..23).map { k ->
                HourlyPoint(hourLabel(k, epochMillis), kelvinToCelsius(baseK), glyph)
            }
            val forecast15 = (0 until 15).map { k ->
                val t = epochMillis + k * 86_400_000L
                val wave = 1.5 * sin(2.0 * PI * k / period + spec.longitudeEastDeg * DEG)
                val tempC = kelvinToCelsius(baseK + wave)
                ForecastDay(
                    label = forecastLabel(k, t), dateText = forecastDate(t),
                    condition = condition, glyph = glyph,
                    lowC = tempC - 1, highC = tempC + 1,
                    nightCondition = nightCondition, nightGlyph = nightGlyph,
                    windText = "恒星风",
                )
            }
            return WeatherSnapshot(
                temperatureC = kelvinToCelsius(currentK),
                highC = kelvinToCelsius(currentK) + 1,
                lowC = kelvinToCelsius(currentK) - 1,
                hourly = hourly,
                forecast = forecast15.take(3),
                forecast15 = forecast15,
                condition = condition,
                nightCondition = nightCondition,
                glyph = glyph,
                nightGlyph = nightGlyph,
                astronomy = astro,
            )
        }

        val ltst = astro.ltstHours
        fun tempAt(hours: Double): Double = mean + amp * cos(lat) * cos((hours - 12.0) * 15.0 * DEG)
        val currentC = kelvinToCelsius(tempAt(ltst))
        val highC = kelvinToCelsius(mean + amp * cos(lat))
        val lowC = kelvinToCelsius(mean - amp * cos(lat))
        val hourly = (-1..23).map { k ->
            val t = epochMillis + k * 3_600_000L
            val h = AstronomyEngine.rotatingBodySolar(t, 24.0).ltstHours
            HourlyPoint(
                timeLabel = hourLabel(k, epochMillis),
                temperatureC = kelvinToCelsius(tempAt(h)),
                glyph = glyph,
            )
        }
        val forecast15 = (0 until 15).map { k ->
            val t = epochMillis + k * 86_400_000L
            val wave = 2.0 * sin(2.0 * PI * k / period + spec.longitudeEastDeg * DEG)
            ForecastDay(
                label = forecastLabel(k, t), dateText = forecastDate(t),
                condition = condition, glyph = glyph,
                lowC = kelvinToCelsius(mean - amp * cos(lat) + wave),
                highC = kelvinToCelsius(mean + amp * cos(lat) + wave),
                nightCondition = nightCondition, nightGlyph = nightGlyph,
                windText = "恒星风",
            )
        }
        return WeatherSnapshot(
            temperatureC = currentC, highC = highC, lowC = lowC, hourly = hourly,
            forecast = forecast15.take(3), forecast15 = forecast15,
            condition = condition, nightCondition = nightCondition,
            glyph = glyph, nightGlyph = nightGlyph, astronomy = astro,
        )
    }

    /** 不可登陆系外天体（气态/亚海王星/成分未知）：主读数为云顶温度（= NASA Archive 平衡温度）。 */
    private fun computeEquilibrium(spec: ClimateSpec, epochMillis: Long, astro: AstronomySnapshot): WeatherSnapshot {
        val tempK = spec.referenceTempK
        if (spec.bodyId == "exo_hd_189733b") {
            // 玻璃雨行星：保持云顶平衡温度口径，条件与风速按 ESA/Hubble 公开资料；
            // 观测为推断/争议口径，不写成已直接拍到下雨。
            return steadySnapshot(
                epochMillis, astro, kelvinToCelsius(tempK), "玻璃雨", WeatherGlyphKind.RAIN, "玻璃雨",
                windText = "超音速风 2 km/s",
            )
        }
        val condition = when {
            tempK >= 1500.0 -> "炽热 云层"
            tempK >= 800.0 -> "高温 云层"
            tempK >= 400.0 -> "高温 霾"
            else -> "云层 反射"
        }
        val windText = if (tempK >= 800.0) "高空风" else "云层环流"
        return steadySnapshot(
            epochMillis, astro, kelvinToCelsius(tempK), condition, WeatherGlyphKind.CLOUD, condition,
            windText = windText,
        )
    }

    /** 冥王星有效反照率能量平衡；定标到 NASA fact sheet 24–38 K（含氮冰升华冷却等效）。 */
    private fun computePluto(spec: ClimateSpec, epochMillis: Long, astro: AstronomySnapshot): WeatherSnapshot {
        val curve = plutoCurveK(plutoSunDistanceAu(epochMillis), spec.latitudeDeg)
        val ha = (astro.ltstHours - 12.0) * 15.0 * DEG
        val cosz = cos(spec.latitudeDeg * DEG) * cos(ha)
        return airlessSnapshot(
            spec, epochMillis, astro, curve,
            "晴 极寒", "夜 极寒", "日照 极弱", "极寒 长夜",
            phaseOverride = astro.ltstHours / 24.0,
            isDayOverride = cosz > 0,
            windText = "微风 1.2 m/s",
        )
    }

    /** 冥王星到一个自转周期的表面温度曲线（K）。 */
    fun plutoCurveK(sunDistanceAu: Double, latDeg: Double, nstep: Int = 120): DoubleArray {
        val tDay = ((1.0 - PLUTO_ORBIT.albedoEff) * S0 / (sunDistanceAu * sunDistanceAu) /
            (PLUTO_ORBIT.emissivity * SIGMA)).pow(0.25)
        return DoubleArray(nstep) { i ->
            val ha = (i + 0.5) / nstep * 2.0 * PI - PI
            val cosz = max(0.0, cos(latDeg * DEG) * cos(ha))
            PLUTO_ORBIT.tNightK + (tDay - PLUTO_ORBIT.tNightK) * sqrt(cosz)
        }
    }

    /** 冥王星日距（AU）：a=39.482、e=0.2488、周期 90560 天、J2000 平近点角 14.86 度。 */
    fun plutoSunDistanceAu(epochMillis: Long): Double {
        val e = PLUTO_ORBIT.eccentricity
        val d = jdTt(epochMillis) - 2451545.0
        val m = (PLUTO_ORBIT.m0Deg + 360.0 * d / PLUTO_ORBIT.periodDays) * DEG
        var E = m
        repeat(8) { E -= (E - e * sin(E) - m) / (1.0 - e * cos(E)) }
        val nu = 2.0 * atan2(sqrt(1 + e) * sin(E / 2), sqrt(1 - e) * cos(E / 2))
        return PLUTO_ORBIT.semiMajorAu * (1 - e * e) / (1 + e * cos(nu))
    }

    private fun jdTt(epochMillis: Long): Double = 2440587.5 + epochMillis / 86_400_000.0 + 69.184 / 86_400.0

    private val PLUTO_ORBIT = PlutoOrbit()

    private class PlutoOrbit {
        val semiMajorAu = 39.482
        val eccentricity = 0.2488
        val periodDays = 90560.0
        val m0Deg = 14.86
        val albedoEff = 0.92
        val emissivity = 0.85
        val tNightK = 28.0
    }

    private fun airlessSnapshot(
        spec: ClimateSpec,
        epochMillis: Long,
        astro: AstronomySnapshot,
        curve: DoubleArray,
        dayCondition: String,
        nightCondition: String,
        dayPhrase: String,
        nightPhrase: String,
        phaseOverride: Double? = null,
        isDayOverride: Boolean? = null,
        windText: String = "无风",
    ): WeatherSnapshot {
        val phase = phaseOverride ?: (astro.ltstHours / 24.0)
        val currentK = samplePeriodic(curve, phase)
        val highK = curve.maxOrNull() ?: currentK
        val lowK = curve.minOrNull() ?: currentK
        val isDay = isDayOverride ?: (astro.solarZenithDeg < 90.0)
        val condition = if (isDay) dayCondition else nightCondition
        val glyph = if (isDay) WeatherGlyphKind.SUN else WeatherGlyphKind.MOON
        val solarDayDays = when (spec.model) {
            ClimateModelKind.MOON -> 29.530588
            ClimateModelKind.PLUTO -> 153.2829
            ClimateModelKind.MERCURY -> 175.94
            else -> 1.0
        }
        fun isDayPhase(p: Double): Boolean = cos(2.0 * PI * (p - 0.5)) > 0.0
        val hourly = (-1..23).map { k ->
            val hPhase = positiveFrac(phase + k / (solarDayDays * 24.0))
            HourlyPoint(
                timeLabel = hourLabel(k, epochMillis),
                temperatureC = kelvinToCelsius(samplePeriodic(curve, hPhase)),
                glyph = if (isDayPhase(hPhase)) WeatherGlyphKind.SUN else WeatherGlyphKind.MOON,
            )
        }
        val halfEarthDayPhase = 0.5 / solarDayDays
        val forecast15 = (0 until 15).map { k ->
            val t = epochMillis + k * 86_400_000L
            val fPhase = phase + k / solarDayDays
            // 每个地球日的高低温取该日前后半日内的极值，不用整月/整年的极端值冒充当日预报。
            val window = (0..4).map { j -> samplePeriodic(curve, fPhase - halfEarthDayPhase + j * halfEarthDayPhase / 2.0) }
            val dayLow = kelvinToCelsius(window.minOrNull() ?: lowK)
            val dayHigh = kelvinToCelsius(window.maxOrNull() ?: highK)
            ForecastDay(
                label = forecastLabel(k, t),
                dateText = forecastDate(t),
                condition = dayPhrase,
                glyph = WeatherGlyphKind.SUN,
                lowC = dayLow,
                highC = dayHigh,
                nightCondition = nightPhrase,
                nightGlyph = WeatherGlyphKind.MOON,
                windText = windText,
            )
        }
        val todayForecast = forecast15.first()
        return WeatherSnapshot(
            temperatureC = kelvinToCelsius(currentK),
            // 状态行最高/最低与 3 日 / 15 日 / 昨日共用同一“当日窗口”口径，不再用整月极值造成矛盾。
            highC = todayForecast.highC,
            lowC = todayForecast.lowC,
            hourly = hourly,
            forecast = forecast15.take(3),
            forecast15 = forecast15,
            condition = condition,
            nightCondition = nightPhrase,
            glyph = glyph,
            nightGlyph = WeatherGlyphKind.MOON,
            astronomy = astro,
        )
    }

    /** 移植 backtest_offline._airless_solve：无大气 1D 表土热传导；月球用 Hayne 温度依赖热导率。 */
    fun airlessCurveK(body: String, latDeg: Double, nstep: Int = 120, cycles: Int = 4,
                      depth: Double = 1.5, nlayers: Int = 50): DoubleArray {
        val isMoon = body == "moon"
        val albedo = if (isMoon) AirlessParams.MOON_ALBEDO else AirlessParams.MERCURY_ALBEDO
        val inertia = if (isMoon) AirlessParams.MOON_INERTIA else AirlessParams.MERCURY_INERTIA
        val rhoC = if (isMoon) AirlessParams.MOON_RHO_C else AirlessParams.MERCURY_RHO_C
        val emissivity = if (isMoon) AirlessParams.MOON_EMISSIVITY else AirlessParams.MERCURY_EMISSIVITY
        val periodS = if (isMoon) 29.530588 * 86400.0 else 87.9691 * 86400.0
        val e = 0.205630
        val lat = latDeg * DEG
        val k = inertia * inertia / rhoC
        val kMercury = AirlessParams.MERCURY_INERTIA * AirlessParams.MERCURY_INERTIA / AirlessParams.MERCURY_RHO_C
        val alpha = k / rhoC
        val dt = periodS / nstep
        val dz = depth / nlayers
        val nsub = max(1, kotlin.math.ceil(alpha * dt / dz / dz / 0.4).toInt())
        val dts = dt / nsub
        val soil = DoubleArray(nlayers) { if (isMoon) 210.0 else 320.0 }
        var ts = soil[0]
        val out = DoubleArray(nstep)
        for (step in 0 until nstep * cycles) {
            val i = step % nstep
            val fSolar = if (isMoon) {
                val ha = 2.0 * PI * (i / nstep.toDouble() - 0.5)
                (1.0 - albedo) * S0 * max(0.0, cos(lat) * cos(ha))
            } else {
                val M = 2.0 * PI * (i / nstep.toDouble())
                var E = M
                repeat(8) { E -= (E - e * sin(E) - M) / (1.0 - e * cos(E)) }
                val nu = 2.0 * atan2(sqrt(1 + e) * sin(E / 2), sqrt(1 - e) * cos(E / 2))
                val r = 0.387098 * (1 - e * e) / (1 + e * cos(nu))
                val theta = 1.5 * M
                (1.0 - albedo) * S0 / (r * r) * max(0.0, cos(lat) * cos(theta - nu))
            }
            val cond = if (isMoon) moonKT(ts) / (dz / 2.0) else kMercury / (dz / 2.0)
            repeat(3) {
                val f = fSolar - emissivity * SIGMA * ts * ts * ts * ts - cond * (ts - soil[0])
                val df = -4.0 * emissivity * SIGMA * ts * ts * ts - cond
                ts = max(20.0, min(900.0, ts - f / df))
            }
            repeat(nsub) {
                val next = soil.copyOf()
                if (isMoon) {
                    val ksList = DoubleArray(nlayers) { moonKT(soil[it]) }
                    val rhoCList = DoubleArray(nlayers) { moonRhoT(soil[it]) * MoonHayne.CP }
                    val kS0 = 0.5 * (moonKT(ts) + ksList[0])
                    next[0] = soil[0] + dts * (cond * (ts - soil[0]) + kS0 * (soil[1] - soil[0]) / dz) / (rhoCList[0] * dz)
                    for (j in 1 until nlayers - 1) {
                        val kJm = 0.5 * (ksList[j - 1] + ksList[j])
                        val kJp = 0.5 * (ksList[j] + ksList[j + 1])
                        next[j] = soil[j] + dts * (kJp * (soil[j + 1] - soil[j]) - kJm * (soil[j] - soil[j - 1])) / (dz * dz * rhoCList[j])
                    }
                    next[nlayers - 1] = next[nlayers - 2]
                } else {
                    val g = cond * (ts - soil[0])
                    next[0] = soil[0] + dts * (g + k * (soil[1] - soil[0]) / dz) / (rhoC * dz)
                    for (j in 1 until nlayers - 1) {
                        next[j] = soil[j] + dts * alpha * (soil[j + 1] - 2 * soil[j] + soil[j - 1]) / (dz * dz)
                    }
                    next[nlayers - 1] = next[nlayers - 2]
                }
                System.arraycopy(next, 0, soil, 0, nlayers)
            }
            if (step >= nstep * (cycles - 1)) out[i] = ts
        }
        return out
    }

    private fun computeGiant(spec: ClimateSpec, epochMillis: Long, astro: AstronomySnapshot): WeatherSnapshot {
        val t1 = spec.referenceTempK
        val t01 = spec.reference01BarK
        val p = spec.referencePressureBar.coerceIn(0.03, 5.0)
        val alpha = if (t01 > 0) log10(t1 / t01) else 0.0
        val ref = t1 * Math.pow(p, alpha)
        val latTerm = spec.latitudeAmpK * (1.0 / 3.0 - sin(spec.latitudeDeg * DEG) * sin(spec.latitudeDeg * DEG))
        val tempC = kelvinToCelsius(ref + latTerm)
        val slot = Math.floorDiv(epochMillis, 6L * 3_600_000L)
        val roll = roll100(
            slot,
            spec.bodyId.hashCode().toLong(),
            Math.round(spec.latitudeDeg * 10.0),
            Math.round(spec.longitudeEastDeg * 10.0),
        )
        val lat = spec.latitudeDeg
        val condition = when (spec.bodyId) {
            "jupiter" -> when {
                // 大红斑位于约 22°S，随木星自转移动；此处按纬度带常驻。
                lat in -28.0..-16.0 -> "大红斑 风暴"
                // 两极为多气旋聚集的极区风暴群，不标成氨云雷暴。
                kotlin.math.abs(lat) >= 70.0 -> "极区 风暴"
                roll < 22 -> "氨云 雷暴"
                else -> "氨云"
            }
            "saturn" -> when {
                lat >= 70.0 -> "六边形急流"
                lat <= -70.0 -> "极区 风暴"
                roll < 20 -> "氨云 雷暴"
                else -> "纬向云带"
            }
            "uranus" -> when {
                kotlin.math.abs(lat) >= 60.0 -> "极区 甲烷霾"
                roll < 18 -> "甲烷云 风暴"
                else -> "甲烷云"
            }
            "neptune" -> when {
                // 大暗斑为瞬变事件：HST 长期监测约每 4–6 年出现一个、寿命 1–6 年（多数 ~2 年），
                // 纬度 22°S–23°N 均有记录；此处按确定性长周期窗口生消，约四成周期有斑。
                lat in -45.0..45.0 && neptuneDarkSpotActive(epochMillis, spec.bodyId) -> "大暗斑 风暴"
                roll < 40 -> "甲烷云"
                else -> "强风"
            }
            else -> "云带"
        }
        val windText = when (spec.bodyId) {
            "jupiter" -> "纬向风 120 m/s"
            // 六边形边壁急流 ~100 m/s、极地气旋实测上限 ~150 m/s（Cassini）；
            // 旧口径 160 m/s 超出观测支撑。
            "saturn" -> "极区风 150 m/s"
            "uranus" -> "纬向风 90 m/s"
            "neptune" -> "超音速风 580 m/s"
            else -> "无风"
        }
        return steadySnapshot(epochMillis, astro, tempC, condition, WeatherGlyphKind.CLOUD, windText = windText)
    }

    /** 海王星大暗斑瞬变窗口：约 5 年周期内约四成周期有斑，斑寿命约 2 年（HST 长期监测口径）。 */
    private fun neptuneDarkSpotActive(epochMillis: Long, bodyId: String): Boolean {
        val periodMillis = 5L * 365 * 86_400_000L
        val lifetimeMillis = 2L * 365 * 86_400_000L
        val index = Math.floorDiv(epochMillis, periodMillis)
        val seed = bodyId.hashCode().toLong()
        val hasSpot = (mix64(index * 1_047_29L + seed) % 10L) < 4L
        if (!hasSpot) return false
        val startOffset = mix64(index * 7_919L + seed) % (periodMillis - lifetimeMillis)
        val elapsed = epochMillis - index * periodMillis
        return elapsed >= startOffset && elapsed < startOffset + lifetimeMillis
    }

    private fun computeDeepSea(epochMillis: Long, astro: AstronomySnapshot): WeatherSnapshot {
        val hourly = (-1..23).map { k ->
            HourlyPoint(hourLabel(k, epochMillis), 3, WeatherGlyphKind.CLOUD)
        }
        val forecast15 = (0 until 15).map { k ->
            ForecastDay(
                label = forecastLabel(k, epochMillis + k * 86_400_000L),
                dateText = forecastDate(epochMillis + k * 86_400_000L),
                condition = "深海 无光", glyph = WeatherGlyphKind.CLOUD,
                lowC = 1, highC = 4, nightCondition = "深海 无光", nightGlyph = WeatherGlyphKind.CLOUD,
                windText = "洋流 0.2 m/s",
            )
        }
        return WeatherSnapshot(3, 4, 1, hourly, forecast15.take(3), forecast15,
            "深海 无光", "深海 无光", WeatherGlyphKind.CLOUD, WeatherGlyphKind.CLOUD, astro)
    }

    private fun computeEarth(spec: ClimateSpec, epochMillis: Long, astro: AstronomySnapshot): WeatherSnapshot {
        val mean = (spec.earthBaseHighC + spec.earthBaseLowC) / 2.0
        val amp = max(0.0, (spec.earthBaseHighC - spec.earthBaseLowC) / 2.0)
        // 目录基准取自 2026-12-21（冬至附近）；按太阳赤纬与纬度补年际季节偏移，保证冬夏方向正确。
        val refSinDecl = -sin(23.44 * DEG)
        fun seasonalShift(t: Long): Double {
            val decl = AstronomyEngine.earthSolar(t, spec.latitudeDeg, spec.longitudeEastDeg).declinationDeg
            val raw = 8.0 * sin(spec.latitudeDeg * DEG) * (sin(decl * DEG) - refSinDecl) / sin(23.44 * DEG)
            return raw.coerceIn(-14.0, 14.0)
        }
        fun tempAt(hours: Double, season: Double, dayIndex: Int): Int {
            val wave = cos(2.0 * PI * (hours - 14.5) / 24.0)
            val dayShift = 2.0 * sin(dayIndex * 0.65 + spec.latitudeDeg * 0.03)
            return (mean + season + amp * wave + dayShift).roundToInt()
        }
        val season0 = seasonalShift(epochMillis)
        val currentC = tempAt(astro.ltstHours, season0, 0)
        val highC = tempAt(14.5, season0, 0)
        val lowC = tempAt(2.5, season0, 0)
        val states = (0 until 15).map { k -> earthDayState(spec, epochMillis + k * 86_400_000L, k, spec.earthBaseHighC) }
        val today = states[0]
        fun hourGlyph(state: EarthDayState, day: Boolean): WeatherGlyphKind = when {
            state.glyph == WeatherGlyphKind.RAIN || state.glyph == WeatherGlyphKind.SNOW -> state.glyph
            day -> state.glyph
            else -> state.nightGlyph
        }
        val hourly = (-1..23).map { k ->
            val t = epochMillis + k * 3_600_000L
            val hAstro = AstronomyEngine.earthSolar(t, spec.latitudeDeg, spec.longitudeEastDeg)
            val tHours = hAstro.ltstHours
            val glyph = hourGlyph(today, hAstro.isDay)
            val precipNow = glyph == WeatherGlyphKind.RAIN || glyph == WeatherGlyphKind.SNOW
            HourlyPoint(
                timeLabel = hourLabel(k, epochMillis),
                temperatureC = tempAt(tHours, seasonalShift(t), 0),
                glyph = glyph,
                precipitationProbabilityPct = if (precipNow) today.precipProb else max(3, today.precipProb - 25),
                precipitationMm = if (precipNow) today.precipMm else 0.0,
                cloudCoverPct = today.cloudPct.coerceIn(0, 100),
            )
        }
        val forecast15 = (0 until 15).map { k ->
            val t = epochMillis + k * 86_400_000L
            val season = seasonalShift(t)
            val shift = season + 2.0 * sin(k * 0.65 + spec.latitudeDeg * 0.03)
            val st = states[k]
            ForecastDay(
                label = forecastLabel(k, t),
                dateText = forecastDate(t),
                condition = st.condition, glyph = st.glyph,
                lowC = (spec.earthBaseLowC + shift).roundToInt(),
                highC = (spec.earthBaseHighC + shift).roundToInt(),
                nightCondition = st.nightCondition, nightGlyph = st.nightGlyph,
                windText = spec.windBaseMps?.let { "东南风 ${String.format(java.util.Locale.US, "%.1f", it)} m/s" } ?: "东南风 3.2 m/s",
                probability = st.precipProb,
            )
        }
        val isDay = astro.isDay
        val curCondition = if (isDay) today.condition else today.nightCondition
        val curGlyph = if (isDay) today.glyph else today.nightGlyph
        return WeatherSnapshot(
            currentC, highC, lowC, hourly, forecast15.take(3), forecast15,
            curCondition, today.nightCondition,
            curGlyph, today.nightGlyph, astro,
            sunriseSunsetText = sunriseSunset(astro.declinationDeg, spec.latitudeDeg),
        )
    }

    private data class EarthDayState(
        val condition: String,
        val glyph: WeatherGlyphKind,
        val nightCondition: String,
        val nightGlyph: WeatherGlyphKind,
        val precipProb: Int,
        val precipMm: Double,
        val cloudPct: Int,
    )

    /** 地球确定性天气状态机：无 weatherSeed 的点位保持基准晴间多云，目录点位按种子与日期生成可复现序列。 */
    private fun earthDayState(spec: ClimateSpec, dayMillis: Long, dayIndex: Int, baseHighC: Double): EarthDayState {
        val seed = spec.weatherSeed
        val base = spec.cloudBasePct ?: 45.0
        if (seed == null) {
            return EarthDayState("晴间多云", WeatherGlyphKind.CLOUD_SUN, "晴", WeatherGlyphKind.MOON, 8, 0.0, base.toInt())
        }
        val dateEpochDay = Instant.ofEpochMilli(dayMillis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val hash = ((seed.toLong() * 1_103_515_245L + dateEpochDay * 7_919L + dayIndex * 31L) ushr 8).toInt().and(0x7FFF)
        val roll = hash % 100
        val seasonal = 6.0 * cos(2.0 * PI * ((dateEpochDay % 365).toDouble()) / 365.0 + spec.latitudeDeg * 0.02)
        val chance = ((spec.precipBaseProbPct ?: 18.0) + seasonal).coerceIn(2.0, 88.0).roundToInt()
        val snow = baseHighC <= 1.0
        return when {
            roll < chance -> {
                val prob = (chance + 18).coerceIn(20, 95)
                val latKey = Math.round(spec.latitudeDeg * 100.0)
                val lonKey = Math.round(spec.longitudeEastDeg * 100.0)
                val intensityRoll = roll100(seed.toLong(), dateEpochDay, dayIndex.toLong(), latKey, lonKey, 1L)
                if (snow) {
                    val (cond, mm) = when {
                        baseHighC <= -8.0 && intensityRoll >= 70 -> "大雪" to 4.5
                        baseHighC >= -3.0 && intensityRoll < 35 -> "小雪" to 1.0
                        else -> "降雪" to 1.8
                    }
                    EarthDayState(cond, WeatherGlyphKind.SNOW, cond, WeatherGlyphKind.SNOW, prob, mm, 92)
                } else {
                    // 暖湿地区的降雨中按确定性独立抽签生成雷阵雨：干燥/寒冷点位不出现，
                    // 避免所有雨天都变成雷暴；阈值随基温分档（约 20%–42% 的暖湿雨天）。
                    val warmHumid = baseHighC >= 18.0 && (spec.humidityBasePct ?: 55.0) >= 60.0
                    val thunderChance = when {
                        baseHighC >= 26.0 -> 42
                        baseHighC >= 22.0 -> 32
                        else -> 20
                    }
                    val thunderRoll = roll100(seed.toLong(), dateEpochDay, dayIndex.toLong(), latKey, lonKey, 2L)
                    if (warmHumid && thunderRoll < thunderChance) {
                        EarthDayState("雷阵雨", WeatherGlyphKind.RAIN, "雷阵雨", WeatherGlyphKind.RAIN, prob, 7.5, 96)
                    } else {
                        val (cond, mm) = when {
                            intensityRoll < 15 -> "大雨" to 9.0
                            intensityRoll < 48 -> "中雨" to 4.8
                            else -> "小雨" to 2.6
                        }
                        EarthDayState(cond, WeatherGlyphKind.RAIN, cond, WeatherGlyphKind.RAIN, prob, mm, 90)
                    }
                }
            }
            roll < chance + 22 -> EarthDayState("阴", WeatherGlyphKind.CLOUD, "阴", WeatherGlyphKind.CLOUD,
                (chance + 4).coerceIn(5, 90), 0.0, 92)
            roll < chance + 55 -> EarthDayState("多云", WeatherGlyphKind.CLOUD_SUN, "多云", WeatherGlyphKind.CLOUD,
                (chance - 4).coerceIn(3, 80), 0.0, base.coerceIn(35.0, 85.0).toInt())
            else -> EarthDayState("晴", WeatherGlyphKind.SUN, "晴", WeatherGlyphKind.MOON,
                max(3, chance - 10), 0.0, max(8.0, base * 0.55).toInt())
        }
    }

    private fun computeConstant(
        spec: ClimateSpec,
        epochMillis: Long,
        astro: AstronomySnapshot,
        condition: String,
        nightCondition: String,
        glyph: WeatherGlyphKind,
    ): WeatherSnapshot {
        val tempK = if (spec.model == ClimateModelKind.VENUS) {
            venusProfileK(spec.elevationM / 1000.0)
        } else {
            spec.referenceTempK
        }
        val tempC = kelvinToCelsius(tempK)
        val windText = if (spec.model == ClimateModelKind.VENUS) "东风 0.4 m/s" else "太阳风 450 km/s"
        return steadySnapshot(epochMillis, astro, tempC, condition, glyph, nightCondition, windText = windText)
    }

    /** VIRA 0–70 km 参考大气：温度按高度线性插值（气压剖面按 ln P 在目录生成期计算）。 */
    fun venusProfileK(altitudeKm: Double): Double =
        interpolate(altitudeKm.coerceIn(0.0, 70.0), VENUS_ALT_KM, VENUS_TEMP_K)

    private fun interpolate(x: Double, xs: DoubleArray, ys: DoubleArray): Double {
        if (x <= xs[0]) return ys[0]
        if (x >= xs[xs.lastIndex]) return ys[ys.lastIndex]
        for (i in 0 until xs.lastIndex) {
            if (x <= xs[i + 1]) {
                val f = (x - xs[i]) / (xs[i + 1] - xs[i])
                return ys[i] + f * (ys[i + 1] - ys[i])
            }
        }
        return ys[ys.lastIndex]
    }

    private fun steadySnapshot(
        epochMillis: Long,
        astro: AstronomySnapshot,
        tempC: Int,
        condition: String,
        glyph: WeatherGlyphKind,
        nightCondition: String = condition,
        windText: String? = null,
    ): WeatherSnapshot {
        val hourly = (-1..23).map { k ->
            HourlyPoint(hourLabel(k, epochMillis), tempC, glyph)
        }
        val forecast15 = (0 until 15).map { k ->
            ForecastDay(
                label = forecastLabel(k, epochMillis + k * 86_400_000L),
                dateText = forecastDate(epochMillis + k * 86_400_000L),
                condition = condition, glyph = glyph,
                lowC = tempC, highC = tempC,
                nightCondition = nightCondition, nightGlyph = glyph,
                windText = windText,
            )
        }
        return WeatherSnapshot(tempC, tempC, tempC, hourly, forecast15.take(3), forecast15,
            condition, nightCondition, glyph, glyph, astro)
    }

    private fun hourLabel(offset: Int, epochMillis: Long): String = if (offset == 0) {
        "现在"
    } else {
        // 逐时标签统一用设备本地钟表小时，避免月球太阳时与手机时间不一致；
        // 温度/相位采样仍按各天体自身周期推进。
        val baseHour = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).hour
        val h = (((baseHour + offset) % 24) + 24) % 24
        String.format(java.util.Locale.US, "%02d:00", h)
    }

    private fun forecastLabel(index: Int, epochMillis: Long): String = when (index) {
        0 -> "今天"
        1 -> "明天"
        else -> weekdayNames[Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).dayOfWeek.value - 1]
    }

    private fun forecastDate(epochMillis: Long): String = dateFormatter.format(Instant.ofEpochMilli(epochMillis))

    private fun sunriseSunset(declDeg: Double, latDeg: Double): String? {
        val pair = AstronomyEngine.sunriseSunsetHours(declDeg, latDeg)
            ?: return if (declDeg * latDeg >= 0.0) "极昼" else "极夜"
        fun fmt(h: Double): String {
            val total = ((h * 60).roundToInt() % 1440 + 1440) % 1440
            return String.format("%02d:%02d", total / 60, total % 60)
        }
        return "${fmt(pair.first)} / ${fmt(pair.second)}"
    }

    private fun positiveFrac(x: Double): Double = ((x % 1.0) + 1.0) % 1.0

    private fun samplePeriodic(curve: DoubleArray, phase: Double): Double {
        val wrapped = ((phase % 1.0) + 1.0) % 1.0
        val pos = wrapped * curve.size
        val i0 = pos.toInt() % curve.size
        val i1 = (i0 + 1) % curve.size
        val f = pos - pos.toInt()
        return curve[i0] * (1.0 - f) + curve[i1] * f
    }

    private fun kelvinToCelsius(k: Double): Int = (k - 273.15).roundToInt()

    private fun atan2(y: Double, x: Double): Double = kotlin.math.atan2(y, x)

    private data class Quadruple(
        val day: String,
        val night: String,
        val dayGlyph: WeatherGlyphKind,
        val nightGlyph: WeatherGlyphKind,
    )
}
