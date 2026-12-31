package com.xinghou.core.domain.destinations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class PagerSettlementPolicyTest {

    @Test
    fun snapsAnyResidualOffsetWhenIdle() {
        assertTrue(shouldSnapOffset(0.0006f, isScrollInProgress = false))
        assertTrue(shouldSnapOffset(0.016f, isScrollInProgress = false))
        assertTrue(shouldSnapOffset(-0.016f, isScrollInProgress = false))
        // 用户截图实测残留约 0.028（14px/497px）也必须归零
        assertTrue(shouldSnapOffset(0.028f, isScrollInProgress = false))
        assertTrue(shouldSnapOffset(0.28f, isScrollInProgress = false))
        assertFalse(shouldSnapOffset(0.016f, isScrollInProgress = true))
        assertFalse(shouldSnapOffset(0.28f, isScrollInProgress = true))
        assertFalse(shouldSnapOffset(0f, isScrollInProgress = false))
        assertFalse(shouldSnapOffset(0.0001f, isScrollInProgress = false))
    }

    @Test
    fun coverStateUsesSameIdleThresholdAsSnap() {
        assertTrue(isPagerCovered(0.2f, isScrollInProgress = true))
        assertTrue(isPagerCovered(0.016f, isScrollInProgress = false))
        assertFalse(isPagerCovered(0.0001f, isScrollInProgress = false))
        assertFalse(isPagerCovered(0f, isScrollInProgress = false))
    }

    @Test
    fun swipeFrameHandlesForwardAndBackwardDirection() {
        // 滑向下一页：当前页 2 为旧页，3 为新页，进度随 offset 增大
        val forwardStart = swipeFrame(currentPage = 2, offsetFraction = 0f, pageCount = 5)
        assertEquals(2, forwardStart.outgoingPage)
        assertEquals(3, forwardStart.incomingPage)
        assertEquals(0f, forwardStart.progress, 0.001f)
        assertEquals(-1f, forwardStart.direction, 0.001f)
        val forwardMid = swipeFrame(currentPage = 2, offsetFraction = 0.3f, pageCount = 5)
        assertEquals(2, forwardMid.outgoingPage)
        assertEquals(3, forwardMid.incomingPage)
        assertEquals(0.3f, forwardMid.progress, 0.001f)

        // 滑回上一页：当前页 2 为旧页，1 为新页，进度随 |offset| 增大
        val backStart = swipeFrame(currentPage = 2, offsetFraction = -0.01f, pageCount = 5)
        assertEquals(2, backStart.outgoingPage)
        assertEquals(1, backStart.incomingPage)
        assertEquals(0.01f, backStart.progress, 0.001f)
        assertEquals(1f, backStart.direction, 0.001f)
        val backMid = swipeFrame(currentPage = 2, offsetFraction = -0.4f, pageCount = 5)
        assertEquals(2, backMid.outgoingPage)
        assertEquals(1, backMid.incomingPage)
        assertEquals(0.4f, backMid.progress, 0.001f)
        assertEquals(0.6f, backMid.spatialT, 0.001f)
        assertTrue(backMid.leftPage == 1 && backMid.rightPage == 2)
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
    fun fuzzSwipeFrameAcrossAllPagesAndExtremeOffsets() {
        val rng = Random(20261231L)
        repeat(3000) {
            val pageCount = rng.nextInt(12) + 1
            val currentPage = rng.nextInt(pageCount + 2) - 1 // 含越界页号
            val offset = when (rng.nextInt(4)) {
                0 -> rng.nextFloat() * 2f - 1f
                1 -> rng.nextFloat() * 0.5f
                2 -> -rng.nextFloat() * 0.5f
                else -> 0f
            }
            val frame = swipeFrame(currentPage, offset, pageCount)
            assertTrue("pageCount=$pageCount currentPage=$currentPage offset=$offset leftPage=${frame.leftPage}",
                frame.leftPage in 0 until maxOf(1, pageCount))
            assertTrue(frame.rightPage in 0 until maxOf(1, pageCount))
            assertTrue(frame.outgoingPage in 0 until maxOf(1, pageCount))
            assertTrue(frame.incomingPage in 0 until maxOf(1, pageCount))
            assertTrue(frame.progress in 0f..1f)
            assertTrue(frame.spatialT in 0f..1f)
            assertTrue(frame.direction == -1f || frame.direction == 1f)
            // 同页时 incoming 必须等于 outgoing（单页场景不产生淡入）。
            if (frame.leftPage == frame.rightPage) {
                assertEquals(frame.leftPage, frame.outgoingPage)
                assertEquals(frame.leftPage, frame.incomingPage)
                assertEquals(0f, frame.progress, 0.001f)
            }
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
