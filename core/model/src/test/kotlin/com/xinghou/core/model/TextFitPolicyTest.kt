package com.xinghou.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** C1：单行实测适配策略在基准字号可放下、需收缩与 200% 字号下的行为。 */
class TextFitPolicyTest {

    @Test
    fun keepsBaseSpWhenTextFits() {
        val result = fitSingleLineSp(baseSp = 24f, minSp = 12f) { true }
        assertEquals(24f, result, 0.001f)
    }

    @Test
    fun shrinksInHalfSpStepsUntilFits() {
        // 宽度 = sp * 5，可用宽度 100 → 最大可放下 20sp
        val result = fitSingleLineSp(baseSp = 24f, minSp = 12f) { sp -> sp * 5f <= 100f }
        assertEquals(20f, result, 0.001f)
    }

    @Test
    fun neverGoesBelowMinSp() {
        val result = fitSingleLineSp(baseSp = 24f, minSp = 12f) { sp -> sp * 5f <= 10f }
        assertEquals(12f, result, 0.001f)
    }

    @Test
    fun neverUpscalesWhenBaseBelowMin() {
        val result = fitSingleLineSp(baseSp = 20f, minSp = 24f) { false }
        assertEquals(20f, result, 0.001f)
    }

    @Test
    fun fontScale200PercentStillGrowsActualSizeWhileFitting() {
        val units = 2f
        val maxWidthPx = 80f
        fun resolved(fontScale: Float): Float = fitSingleLineSp(baseSp = 24f, minSp = 10f) { sp ->
            sp * fontScale * units <= maxWidthPx
        }

        val at100 = resolved(1f)
        val at200 = resolved(2f)
        assertEquals(24f, at100, 0.001f)
        assertTrue("200% 下应在 minSp 以上收缩到可放下：$at200", at200 < 24f && at200 >= 10f)
        val rendered100 = at100 * 1f * units
        val rendered200 = at200 * 2f * units
        assertTrue("200% 实际渲染宽度应大于 100%：$rendered200 vs $rendered100", rendered200 > rendered100)
        assertTrue("200% 仍不得溢出可用宽度：$rendered200", rendered200 <= maxWidthPx + 0.001f)
    }
}
