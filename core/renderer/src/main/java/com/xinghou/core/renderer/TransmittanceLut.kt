package com.xinghou.core.renderer

import kotlin.math.exp
import kotlin.math.max

/**
 * 2D 透射率 LUT（128×64 RGBA8）：按 Hillaire 2020 思路预计算视线天顶角与海拔对应的
 * 瑞利 + 米氏大气透射率，供天空着色器采样实现大气散射与空气透视。
 * 纯 Kotlin 生成，无 Android 依赖，可在 JVM 单测中验证。
 */
object TransmittanceLut {
    const val WIDTH = 128
    const val HEIGHT = 64

    private const val ATMOSPHERE_TOP_KM = 60.0
    private const val RAYLEIGH_SCALE_HEIGHT_KM = 8.0
    private const val MIE_SCALE_HEIGHT_KM = 1.2
    // 地球海平面散射/消光系数（1/km）：瑞利 RGB 与米氏消光。
    private const val BETA_R = 0.0058
    private const val BETA_G = 0.0135
    private const val BETA_B = 0.0331
    private const val BETA_MIE = 0.0040
    private val lutCache: ByteArray by lazy { generate() }

    /** 进程内缓存的 LUT（只读共享，避免每个 GL 上下文重复计算）。 */
    fun lutData(): ByteArray = lutCache

    /** 生成 RGBA8 字节数组（行主序；y=0 为海平面，y=HEIGHT-1 为大气顶；x 映射 cos 天顶角 -1..1）。 */
    fun generate(): ByteArray {
        val data = ByteArray(WIDTH * HEIGHT * 4)
        var index = 0
        for (y in 0 until HEIGHT) {
            val altitude01 = y.toDouble() / (HEIGHT - 1)
            val altitudeKm = altitude01 * ATMOSPHERE_TOP_KM
            for (x in 0 until WIDTH) {
                val cosZenith = (x.toDouble() / (WIDTH - 1)) * 2.0 - 1.0
                data[index++] = toByte(transmittance(altitudeKm, cosZenith, BETA_R))
                data[index++] = toByte(transmittance(altitudeKm, cosZenith, BETA_G))
                data[index++] = toByte(transmittance(altitudeKm, cosZenith, BETA_B))
                data[index++] = 0xFF.toByte()
            }
        }
        return data
    }

    /** 平面平行大气近似 + 球面曲率修正：斜程光学深度 = beta * H * rho(h) / max(cosTheta, 0.08)。 */
    private fun transmittance(altitudeKm: Double, cosZenith: Double, beta: Double): Double {
        if (cosZenith <= -0.02) return 0.0
        val density = exp(-altitudeKm / RAYLEIGH_SCALE_HEIGHT_KM)
        val mieDensity = exp(-altitudeKm / MIE_SCALE_HEIGHT_KM)
        val cosClamped = max(cosZenith, 0.08)
        val rayleighTau = beta * RAYLEIGH_SCALE_HEIGHT_KM * density / cosClamped
        val mieTau = BETA_MIE * MIE_SCALE_HEIGHT_KM * mieDensity / cosClamped
        val curvature = 1.0 + (1.0 - cosZenith) * (altitudeKm / ATMOSPHERE_TOP_KM) * 0.6
        return exp(-(rayleighTau + mieTau) * curvature).coerceIn(0.0, 1.0)
    }

    private fun toByte(value: Double): Byte = (value.coerceIn(0.0, 1.0) * 255.0 + 0.5).toInt().toByte()
}
