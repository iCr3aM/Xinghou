package com.xinghou.core.domain.destinations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class PagerSettlementPolicyTest {

    @Test
    fun snapsSmallResidualOffsetWhenIdle() {
        assertTrue(shouldSnapOffset(0.016f, isScrollInProgress = false))
        assertTrue(shouldSnapOffset(-0.016f, isScrollInProgress = false))
        assertFalse(shouldSnapOffset(0.016f, isScrollInProgress = true))
        assertFalse(shouldSnapOffset(0.25f, isScrollInProgress = false))
        assertFalse(shouldSnapOffset(0f, isScrollInProgress = false))
    }

    @Test
    fun forbidsAnimatedScrollDuringTransition() {
        assertFalse(allowAnimatedExternalScroll(transitionActive = true, isScrollInProgress = false))
        assertFalse(allowAnimatedExternalScroll(transitionActive = false, isScrollInProgress = true))
        assertTrue(allowAnimatedExternalScroll(transitionActive = false, isScrollInProgress = false))
    }

    @Test
    fun swipeLayersCrossfadeOldOutThenNewIn() {
        val start = swipeLayers(0f)
        assertEquals(1f, start.oldFade, 0.001f)
        assertEquals(0f, start.newFade, 0.001f)
        assertEquals(0f, start.bridgeBlur, 0.001f)

        val mid = swipeLayers(0.5f)
        assertTrue(mid.oldFade < 0.5f && mid.newFade < 0.5f && mid.bridgeBlur > 0f)

        val end = swipeLayers(1f)
        assertEquals(0f, end.oldFade, 0.001f)
        assertEquals(1f, end.newFade, 0.001f)
        assertEquals(0f, end.bridgeBlur, 0.001f)

        for (i in 0..100) {
            val layers = swipeLayers(i / 100f)
            assertTrue(layers.oldFade in 0f..1f)
            assertTrue(layers.newFade in 0f..1f)
            assertTrue(layers.bridgeBlur in 0f..1f)
        }
    }

    @Test
    fun fuzzRapidSelectionEventsAlwaysConverge() {
        val rng = Random(20261230L)
        var offset = 0f
        var scrolling = false
        repeat(2000) {
            when (rng.nextInt(5)) {
                0 -> scrolling = true
                1 -> {
                    scrolling = false
                    if (shouldSnapOffset(offset, scrolling)) offset = 0f
                }
                2 -> offset = rng.nextFloat() * 0.4f - 0.2f
                3 -> scrolling = false
                4 -> {
                    val transitionActive = rng.nextBoolean()
                    val instant = !allowAnimatedExternalScroll(transitionActive, scrolling)
                    if (instant) offset = 0f
                }
            }
        }
        scrolling = false
        if (shouldSnapOffset(offset, scrolling)) offset = 0f
        assertEquals(0f, offset, 0.001f)
    }
}
