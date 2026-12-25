package com.xinghou.core.domain.destinations

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeRevealTest {
    @Test
    fun slow_drag_uses_forty_percent_threshold() {
        assertFalse(settleReveal(currentPx = 39f, revealWidthPx = 100f, velocityPxPerSec = 0f))
        assertTrue(settleReveal(currentPx = 40f, revealWidthPx = 100f, velocityPxPerSec = 0f))
        assertTrue(settleReveal(currentPx = 100f, revealWidthPx = 100f, velocityPxPerSec = 0f))
    }

    @Test
    fun fast_open_fling_keeps_revealed_and_fast_close_fling_retracts() {
        assertTrue(settleReveal(currentPx = 10f, revealWidthPx = 100f, velocityPxPerSec = 400f))
        assertFalse(settleReveal(currentPx = 95f, revealWidthPx = 100f, velocityPxPerSec = -400f))
    }

    @Test
    fun boundary_and_invalid_values_stay_closed() {
        assertFalse(settleReveal(currentPx = -20f, revealWidthPx = 100f))
        assertFalse(settleReveal(currentPx = 200f, revealWidthPx = 0f))
        assertFalse(settleReveal(currentPx = Float.NaN, revealWidthPx = 100f))
        assertFalse(settleReveal(currentPx = 100f, revealWidthPx = 100f, velocityPxPerSec = Float.NaN))
    }
}
