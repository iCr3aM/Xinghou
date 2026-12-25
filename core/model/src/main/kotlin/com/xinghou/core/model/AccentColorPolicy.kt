package com.xinghou.core.model

import kotlin.math.floor
import kotlin.math.pow

data class FunctionalAccentColors(val accentArgb: Long, val onAccentArgb: Long)

/**
 * 场景强调色到功能色的规范化：与 Aurora 混合保留色相，向白色二分混合直到对
 * plate / Basalt / canvas 对比度 ≥ 4.6，按钮前景在深/浅墨色中取对比更高者。
 */
object AccentColorPolicy {
    const val AURORA: Long = 0xFF7FE3D2
    const val ON_AURORA: Long = 0xFF06231F
    const val OBSIDIAN: Long = 0xFF0E1117
    const val BASALT: Long = 0xFF141821
    const val VOID: Long = 0xFF080A0F
    const val INK1: Long = 0xFFF5F7FA
    const val WHITE: Long = 0xFFFFFFFF
    private const val MIN_CONTRAST = 4.6

    fun resolve(sceneAccentArgb: Long?): FunctionalAccentColors {
        if (sceneAccentArgb == null) return FunctionalAccentColors(AURORA, ON_AURORA)
        val scene = sceneAccentArgb or 0xFF000000L
        val base = mixDouble(AURORA, scene, 0.65f.toDouble())
        val plate = mixDouble(OBSIDIAN, scene, 0.06f.toDouble())
        val backgrounds = longArrayOf(plate, BASALT, VOID)
        fun minContrast(candidate: Long): Double = backgrounds.minOf { contrastRatio(candidate, it) }
        var accent = base
        if (minContrast(base) < MIN_CONTRAST) {
            var lo = 0.0
            var hi = 0.85
            repeat(64) {
                val mid = (lo + hi) / 2.0
                if (minContrast(mixDouble(base, WHITE, mid)) >= MIN_CONTRAST) hi = mid else lo = mid
            }
            accent = mixDouble(base, WHITE, hi)
            if (minContrast(accent) < MIN_CONTRAST) accent = mixDouble(base, WHITE, 0.95)
        }
        val onAccent = if (contrastRatio(accent, OBSIDIAN) >= contrastRatio(accent, INK1)) OBSIDIAN else INK1
        return FunctionalAccentColors(accent or 0xFF000000L, onAccent)
    }

    fun relativeLuminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b)
    }

    private fun channel(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    fun contrastRatio(foregroundArgb: Long, backgroundArgb: Long): Double {
        val la = relativeLuminance(foregroundArgb)
        val lb = relativeLuminance(backgroundArgb)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    fun mixArgb(first: Long, second: Long, fraction: Float): Long =
        mixDouble(first, second, fraction.coerceIn(0f, 1f).toDouble())

    private fun mixDouble(first: Long, second: Long, fraction: Double): Long {
        val f = fraction.coerceIn(0.0, 1.0)
        fun channelAt(shift: Int): Int {
            val a = ((first shr shift) and 0xFF).toInt()
            val b = ((second shr shift) and 0xFF).toInt()
            return floor(a * (1 - f) + b * f + 0.5).toInt().coerceIn(0, 255)
        }
        return 0xFF000000L or
            (channelAt(16).toLong() shl 16) or
            (channelAt(8).toLong() shl 8) or
            channelAt(0).toLong()
    }

    /** 分页连续位置插值：position 为 currentPage + currentPageOffsetFraction，边界夹紧。 */
    fun interpolatePagerAccent(accents: List<Long>, position: Float): Long {
        if (accents.isEmpty()) return AURORA
        if (accents.size == 1) return accents[0] or 0xFF000000L
        val last = accents.lastIndex
        val clamped = position.coerceIn(0f, last.toFloat())
        val base = floor(clamped.toDouble()).toInt().coerceIn(0, last)
        val next = (base + 1).coerceAtMost(last)
        val frac = (clamped - base).coerceIn(0f, 1f)
        return mixArgb(accents[base], accents[next], frac)
    }
}
