package com.xinghou.core.designsystem.theme

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import com.xinghou.core.designsystem.component.PHASE_OFFSET_FADE_CYCLES
import com.xinghou.core.designsystem.component.glyphDropAlpha
import com.xinghou.core.designsystem.component.glyphPhaseOffset
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPolicyTest {

    @Test
    fun motionSpecDisabledReturnsSnapAndEnabledKeepsActiveSpec() {
        val active = tween<Float>(300)
        val disabled = motionSpec(false, active)
        assertSame(active, motionSpec(true, active))
        // snap 在任意时刻直接返回目标值，不产生中间帧
        val disabledAnim = TargetBasedAnimation(disabled, Float.VectorConverter, 0f, 1f)
        assertEquals(1f, disabledAnim.getValueFromNanos(0L), 0f)
        assertEquals(1f, disabledAnim.getValueFromNanos(123L), 0f)
        // 开启动效时 0 时刻仍从初值起步
        val activeAnim = TargetBasedAnimation(active, Float.VectorConverter, 0f, 1f)
        assertEquals(0f, activeAnim.getValueFromNanos(0L), 0f)
    }

    @Test
    fun localMotionEnabledDefaultIsEnabled() {
        assertTrue(DefaultMotionEnabled)
    }

    @Test
    fun iconLoopPeriodsStayWithinFourToTwentySeconds() {
        val periods = listOf(
            MotionTokens.IconLoop.weatherPeriodMs,
            MotionTokens.IconLoop.metricPeriodMs,
        )
        periods.forEach { period ->
            assertTrue("周期 $period 应落在 4–20 秒", period in 4_000..20_000)
        }
    }

    @Test
    fun navigationTransitionTimingsFollowEnterSlowExitFastAndHighDampingExit() {
        val pageIn = MotionTokens.Transition.pageIn
        val pageOut = MotionTokens.Transition.pageOut
        // 进入慢、退出快；不照搬外部参考的 600ms 长淡入
        assertTrue("进入应慢于退出", pageIn.durationMillis > pageOut.durationMillis)
        assertTrue("进入时长应落在 200–400ms: ${pageIn.durationMillis}", pageIn.durationMillis in 200..400)
        assertTrue("退出时长应落在 150–300ms: ${pageOut.durationMillis}", pageOut.durationMillis in 150..300)
        // 退出弹簧高阻尼短响应：阻尼更大、刚度更高
        val sheetIn = MotionTokens.Transition.sheetIn
        val sheetOut = MotionTokens.Transition.sheetOut
        assertTrue("退出阻尼不低于进入", sheetOut.dampingRatio >= sheetIn.dampingRatio)
        assertTrue("退出刚度高于进入", sheetOut.stiffness > sheetIn.stiffness)
        assertTrue("退出弹簧阻尼应接近临界阻尼", sheetOut.dampingRatio in 0.9f..1.05f)
    }

    @Test
    fun glyphPhaseOffsetIsZeroWhenStatic() {
        for (ordinal in 0..32) {
            assertEquals(0f, glyphPhaseOffset(0f, ordinal), 0f)
        }
        assertEquals(0f, glyphPhaseOffset(-0.2f, 4), 0f)
    }

    @Test
    fun glyphPhaseOffsetFadesInFromZeroWithoutStep() {
        // 从静止开启时错峰从 0 连续淡入，不在开启瞬间跳到 ordinal 偏移
        val tiny = glyphPhaseOffset(0.001f, 12)
        assertTrue("开启瞬间应接近 0，实测 $tiny", tiny in 0f..0.003f)
        val mid = glyphPhaseOffset(PHASE_OFFSET_FADE_CYCLES, 12)
        assertEquals((PHASE_OFFSET_FADE_CYCLES + 12 * 0.113f) % 1f, mid, 1e-3f)
    }

    @Test
    fun precipitationGlyphsFadeBeforeTheyWrap() {
        assertEquals(0f, glyphDropAlpha(0f), 0f)
        assertEquals(0f, glyphDropAlpha(1f), 0f)
        assertEquals(1f, glyphDropAlpha(0.5f), 1e-6f)
        for (step in 0..1000) {
            val t = step / 1000f
            assertTrue(glyphDropAlpha(t) in 0f..1f)
            assertEquals(glyphDropAlpha(t), glyphDropAlpha(1f - t), 1e-5f)
        }
    }

    @Test
    fun glyphPhaseOffsetWrapsIntoUnitRangeAndOffsetsByOrdinal() {
        assertEquals(0.5f, glyphPhaseOffset(0.5f, 0), 1e-6f)
        val shifted = glyphPhaseOffset(0.95f, 2)
        assertEquals((0.95f + 2 * 0.113f) % 1f, shifted, 1e-5f)
        for (ordinal in 0..40) {
            val value = glyphPhaseOffset(0.37f, ordinal)
            assertTrue("相位偏移应在 [0,1): $value", value >= 0f && value < 1f)
        }
    }
}
