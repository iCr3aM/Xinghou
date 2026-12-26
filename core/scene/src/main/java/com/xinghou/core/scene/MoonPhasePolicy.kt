package com.xinghou.core.scene

/**
 * 月相纯函数：以 2000-01-06 18:14 UTC 朔（新月）为历元，按朔望月 29.530588853 天推算。
 * phase ∈ [0,1)：0 朔、0.25 上弦、0.5 望、0.75 下弦；illumination = (1 - cos(2π * phase)) / 2。
 */
object MoonPhasePolicy {
    private const val SYNODIC_MONTH_MS = 29.530588853 * 86_400_000.0
    private const val EPOCH_NEW_MOON_MS = 947_182_440_000L // 2000-01-06T18:14:00Z

    fun phaseFor(epochMillis: Long): Float {
        val age = ((epochMillis - EPOCH_NEW_MOON_MS) % SYNODIC_MONTH_MS.toLong() + SYNODIC_MONTH_MS.toLong()) %
            SYNODIC_MONTH_MS.toLong()
        return (age / SYNODIC_MONTH_MS).toFloat().coerceIn(0f, 0.9999f)
    }

    fun illumination(phase: Float): Float {
        val p = ((phase % 1f) + 1f) % 1f
        return ((1.0 - kotlin.math.cos(2.0 * kotlin.math.PI * p)) / 2.0).toFloat().coerceIn(0f, 1f)
    }

    /** 地照强度：朔前后最亮（地球夜半球朝向月面），望前后最暗。 */
    fun earthshine(phase: Float): Float {
        val p = ((phase % 1f) + 1f) % 1f
        val newMoonCloseness = 1f - kotlin.math.min(p, 1f - p) * 2f
        return (0.08f + 0.34f * newMoonCloseness.coerceIn(0f, 1f))
    }
}
