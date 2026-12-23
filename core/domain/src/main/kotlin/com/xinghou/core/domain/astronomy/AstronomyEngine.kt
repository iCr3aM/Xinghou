package com.xinghou.core.domain.astronomy

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

private const val DEG = PI / 180.0
private const val RAD = 180.0 / PI
private const val JD_UNIX_EPOCH = 2440587.5
private const val JD_J2000 = 2451545.0
private const val MS_PER_DAY = 86_400_000.0
private const val TT_MINUS_UTC_S = 69.184
private const val MARS_SOL_S = 88775.244
private const val MOON_SYNODIC_D = 29.530588
private const val MERCURY_ORBIT_D = 87.9691
private const val MERCURY_E = 0.205630
private const val MERCURY_M_J2000_DEG = 174.796
private const val MERCURY_THETA_J2000_DEG = 329.5469
private const val MOON_NEW_MOON_JD = 2451550.09765

private val PBS_TERMS = doubleArrayOf(
    0.0071, 2.2353, 49.409,
    0.0057, 2.7543, 168.173,
    0.0039, 1.1177, 191.837,
    0.0037, 15.7866, 21.736,
    0.0021, 2.1354, 15.704,
    0.0020, 2.4694, 95.528,
    0.0018, 32.8493, 49.095,
)

data class AstronomySnapshot(
    val ltstHours: Double,
    val lsDeg: Double,
    val declinationDeg: Double,
    val sunDistanceAu: Double,
    val solarZenithDeg: Double,
    val solarAzimuthDeg: Double,
) {
    val isDay: Boolean get() = solarZenithDeg < 90.0
}

/** 纯 Kotlin 离线天文几何引擎；火星部分逐式移植 NASA GISS Mars24 算法。 */
object AstronomyEngine {

    private fun mod(x: Double, y: Double): Double = x - y * floor(x / y)

    private fun jdUt(epochMillis: Long): Double = JD_UNIX_EPOCH + epochMillis / MS_PER_DAY
    private fun jdTt(epochMillis: Long): Double = jdUt(epochMillis) + TT_MINUS_UTC_S / 86_400.0

    /** Mars24 官方算法；经度使用 IAU 东经，纬度为 planetographic。 */
    fun mars24(epochMillis: Long, latDeg: Double, lonEastDeg: Double,
               ttMinusUtcS: Double = TT_MINUS_UTC_S): AstronomySnapshot {
        val jdTt = jdUt(epochMillis) + ttMinusUtcS / 86_400.0
        val d = jdTt - JD_J2000
        val m = mod(19.3871 + 0.52402073 * d, 360.0)
        val alphaFms = mod(270.3871 + 0.524038496 * d, 360.0)
        var pbs = 0.0
        for (i in PBS_TERMS.indices step 3) {
            pbs += PBS_TERMS[i] * cos(mod(0.985626 * d / PBS_TERMS[i + 1] + PBS_TERMS[i + 2], 360.0) * DEG)
        }
        val nuMinusM = (10.691 + 3.0e-7 * d) * sin(m * DEG) +
            0.623 * sin(2 * m * DEG) +
            0.050 * sin(3 * m * DEG) +
            0.005 * sin(4 * m * DEG) +
            0.0005 * sin(5 * m * DEG) + pbs
        val ls = mod(alphaFms + nuMinusM, 360.0)
        val eotDeg = 2.861 * sin(2 * ls * DEG) - 0.071 * sin(4 * ls * DEG) +
            0.002 * sin(6 * ls * DEG) - nuMinusM
        val mstH = mod(24.0 * ((jdTt - 2451549.5) / 1.0274912517 + 44796.0 - 0.0009626), 24.0)
        val lonWest = mod(360.0 - lonEastDeg, 360.0)
        val lmstH = mod(mstH - lonWest / 15.0, 24.0)
        val ltstH = mod(lmstH + eotDeg / 15.0, 24.0)
        val subsolarLonWest = mod(mstH * 15.0 + eotDeg + 180.0, 360.0)
        val decl = asin(0.42565 * sin(ls * DEG)) * RAD + 0.25 * sin(ls * DEG)
        val rAu = 1.52367934 * (1.00436 - 0.09309 * cos(m * DEG) - 0.004336 * cos(2 * m * DEG) -
            0.00031 * cos(3 * m * DEG) - 0.00003 * cos(4 * m * DEG))
        val hourAngle = (mod(lonWest - subsolarLonWest + 180.0, 360.0) - 180.0) * DEG
        val phi = latDeg * DEG
        val dec = decl * DEG
        val cosZenith = (sin(dec) * sin(phi) + cos(dec) * cos(phi) * cos(hourAngle)).coerceIn(-1.0, 1.0)
        val zenith = acos(cosZenith) * RAD
        val azimuth = mod(atan2(sin(hourAngle), cos(phi) * tan(dec) - sin(phi) * cos(hourAngle)) * RAD, 360.0)
        return AstronomySnapshot(ltstH, ls, decl, rAu, zenith, azimuth)
    }

    /** 地球太阳几何：NOAA 赤纬与均时差近似，离线足够驱动日变化曲线。 */
    fun earthSolar(epochMillis: Long, latDeg: Double, lonEastDeg: Double): AstronomySnapshot {
        val jd = jdUt(epochMillis)
        val n = jd - JD_J2000
        val L = mod(280.460 + 0.9856474 * n, 360.0)
        val g = mod(357.528 + 0.9856003 * n, 360.0)
        val lambda = L + 1.915 * sin(g * DEG) + 0.020 * sin(2 * g * DEG)
        val decl = asin(0.39779 * sin(lambda * DEG)) * RAD
        val eotMin = 4.0 * (L - 0.0057183 - lambda + 1.915 * sin(g * DEG) + 0.020 * sin(2 * g * DEG))
        val utcHours = mod(epochMillis / 3_600_000.0, 24.0)
        val ltstH = mod(utcHours + lonEastDeg / 15.0 - eotMin / 60.0, 24.0)
        val hourAngle = (ltstH - 12.0) * 15.0 * DEG
        val phi = latDeg * DEG
        val dec = decl * DEG
        val cosZenith = (sin(dec) * sin(phi) + cos(dec) * cos(phi) * cos(hourAngle)).coerceIn(-1.0, 1.0)
        val zenith = acos(cosZenith) * RAD
        val azimuth = mod(atan2(sin(hourAngle), cos(phi) * tan(dec) - sin(phi) * cos(hourAngle)) * RAD, 360.0)
        val rAu = 1.00014 - 0.01671 * cos(g * DEG) - 0.00014 * cos(2 * g * DEG)
        return AstronomySnapshot(ltstH, mod(lambda, 360.0), decl, rAu, zenith, azimuth)
    }

    /** 月球太阳时：以朔望月 29.530588 天为周期，LTST 正午对应月昼中点。 */
    fun moonSolar(epochMillis: Long, latDeg: Double, lonEastDeg: Double): AstronomySnapshot {
        val jd = jdUt(epochMillis)
        val phase = mod((jd - MOON_NEW_MOON_JD) / MOON_SYNODIC_D - lonEastDeg / 360.0, 1.0)
        val ltstH = phase * 24.0
        val hourAngle = (ltstH - 12.0) * 15.0 * DEG
        val phi = latDeg * DEG
        val cosZenith = (cos(phi) * cos(hourAngle)).coerceIn(-1.0, 1.0)
        return AstronomySnapshot(
            ltstHours = ltstH,
            lsDeg = mod((jd - MOON_NEW_MOON_JD) / MOON_SYNODIC_D * 360.0, 360.0),
            declinationDeg = 0.0,
            sunDistanceAu = 1.0,
            solarZenithDeg = acos(cosZenith) * RAD,
            solarAzimuthDeg = mod(atan2(sin(hourAngle), cos(phi) * tan(0.05 * DEG) - sin(phi) * cos(hourAngle)) * RAD, 360.0),
        )
    }

    /** 水星 3:2 自旋轨道共振 + 偏心轨道，返回本地太阳时相位与日距。 */
    fun mercurySolar(epochMillis: Long, lonEastDeg: Double): AstronomySnapshot {
        val d = jdTt(epochMillis) - JD_J2000
        val mDeg = mod(MERCURY_M_J2000_DEG + 360.0 * d / MERCURY_ORBIT_D, 360.0)
        val M = mDeg * DEG
        var E = M
        repeat(8) { E -= (E - MERCURY_E * sin(E) - M) / (1.0 - MERCURY_E * cos(E)) }
        val nu = 2.0 * atan2(sqrt(1 + MERCURY_E) * sin(E / 2), sqrt(1 - MERCURY_E) * cos(E / 2))
        val rAu = 0.387098 * (1 - MERCURY_E * MERCURY_E) / (1 + MERCURY_E * cos(nu))
        val thetaDeg = mod(MERCURY_THETA_J2000_DEG + 1.5 * (mDeg - MERCURY_M_J2000_DEG), 360.0)
        // 太阳时角 H = lon + theta − nu；H = 0 为当地正午。
        val hRad = (lonEastDeg + thetaDeg - nu * RAD) * DEG
        val ltstH = mod(12.0 + hRad * RAD / 15.0, 24.0)
        return AstronomySnapshot(
            ltstHours = ltstH,
            lsDeg = mod(mDeg, 360.0),
            declinationDeg = 0.03,
            sunDistanceAu = rAu,
            solarZenithDeg = acos(cos(hRad).coerceIn(-1.0, 1.0)) * RAD,
            solarAzimuthDeg = mod(hRad * RAD, 360.0),
        )
    }

    /** 其余天体：按自转周期给出本地太阳时相位，用于昼夜标签与逐时轴。 */
    fun rotatingBodySolar(epochMillis: Long, rotationHours: Double, retrograde: Boolean = false): AstronomySnapshot {
        val hours = epochMillis / 3_600_000.0
        val sign = if (retrograde) -1.0 else 1.0
        val ltstH = mod(12.0 + sign * hours / rotationHours * 24.0, 24.0)
        val hourAngle = (ltstH - 12.0) * 15.0 * DEG
        return AstronomySnapshot(
            ltstHours = ltstH,
            lsDeg = mod(hours / (365.25 * 24.0) * 360.0, 360.0),
            declinationDeg = 0.0,
            sunDistanceAu = 1.0,
            solarZenithDeg = acos(cos(hourAngle).coerceIn(-1.0, 1.0)) * RAD,
            solarAzimuthDeg = mod(hourAngle * RAD, 360.0),
        )
    }

    fun marsLsAndDistance(epochMillis: Long): Pair<Double, Double> {
        val a = mars24(epochMillis, 0.0, 0.0)
        return a.lsDeg to a.sunDistanceAu
    }

    fun marsSolDurationMs(): Long = (MARS_SOL_S * 1000.0).toLong()

    /** 由太阳赤纬与纬度给出当地太阳时日出/日落小时；极昼极夜返回 null。 */
    fun sunriseSunsetHours(declinationDeg: Double, latDeg: Double): Pair<Double, Double>? {
        val cosH = -sin(latDeg * DEG) * sin(declinationDeg * DEG) / (cos(latDeg * DEG) * cos(declinationDeg * DEG))
        if (cosH < -1.0 || cosH > 1.0) return null
        val halfDay = acos(cosH) * RAD / 15.0
        return (12.0 - halfDay) to (12.0 + halfDay)
    }

    private fun tan(x: Double): Double = sin(x) / cos(x)
}
