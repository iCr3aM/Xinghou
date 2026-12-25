package com.xinghou.core.domain.selection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionFeedbackPolicyTest {

    @Test
    fun delayIs180WhenMotionEnabledOtherwiseZero() {
        assertEquals(180L, selectionFeedbackDelayMillis(true))
        assertEquals(0L, selectionFeedbackDelayMillis(false))
    }

    @Test
    fun gateRejectsRepeatedStartsUntilReset() {
        val gate = SelectionGate()
        assertTrue(gate.tryStart())
        assertFalse(gate.tryStart())
        assertFalse(gate.tryStart())
        gate.reset()
        assertTrue(gate.tryStart())
        assertFalse(gate.tryStart())
    }
}
