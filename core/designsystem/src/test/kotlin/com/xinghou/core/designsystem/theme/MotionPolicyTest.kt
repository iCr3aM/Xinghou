package com.xinghou.core.designsystem.theme

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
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
            MotionTokens.IconLoop.advicePeriodMs,
            MotionTokens.IconLoop.metricPeriodMs,
        )
        periods.forEach { period ->
            assertTrue("周期 $period 应落在 4–20 秒", period in 4_000..20_000)
        }
    }

    @Test
    fun glyphPhaseOffsetIsZeroWhenStatic() {
        for (ordinal in 0..32) {
            assertEquals(0f, glyphPhaseOffset(0f, ordinal), 0f)
        }
        assertEquals(0f, glyphPhaseOffset(-0.2f, 4), 0f)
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
