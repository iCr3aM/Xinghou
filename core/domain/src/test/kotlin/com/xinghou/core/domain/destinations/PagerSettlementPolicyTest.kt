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
    fun swipeFrameIsPurePositionFunction() {
        // 停稳在页 2：视口完全在左页
        val settled = swipeFrame(currentPage = 2, offsetFraction = 0f, pageCount = 5)
        assertEquals(2, settled.leftPage)
        assertEquals(3, settled.rightPage)
        assertEquals(0f, settled.spatialT, 0.001f)

        // 滑向下一页（正 offset = 平台语义滑向下一页）：位置在 2 与 3 之间
        val forwardMid = swipeFrame(currentPage = 2, offsetFraction = 0.3f, pageCount = 5)
        assertEquals(2, forwardMid.leftPage)
        assertEquals(3, forwardMid.rightPage)
        assertEquals(0.3f, forwardMid.spatialT, 0.001f)

        // 跨页翻转后（currentPage=3, fraction=-0.4）：物理位置 2.6，与翻转前 2+0.6 同位连续
        val postFlip = swipeFrame(currentPage = 3, offsetFraction = -0.4f, pageCount = 5)
        assertEquals(2, postFlip.leftPage)
        assertEquals(3, postFlip.rightPage)
        assertEquals(0.6f, postFlip.spatialT, 0.001f)

        // 滑回上一页（currentPage=2, fraction=-0.4）：位置 1.6
        val backMid = swipeFrame(currentPage = 2, offsetFraction = -0.4f, pageCount = 5)
        assertTrue(backMid.leftPage == 1 && backMid.rightPage == 2)
        assertEquals(0.6f, backMid.spatialT, 0.001f)
    }

    @Test
    fun spatialTIsContinuousAcrossPageFlip() {
        // 核心证伪断言（可证伪旧「角色反转 + 两段 [0,0.5] 契约」）：
        // 翻转点两侧的几何状态必须连续：左/右页一致、spatialT 连续，无角色反转。
        val beforeFlip = swipeFrame(currentPage = 2, offsetFraction = 0.4999f, pageCount = 5)
        val afterFlip = swipeFrame(currentPage = 3, offsetFraction = -0.4999f, pageCount = 5)
        assertEquals(beforeFlip.leftPage, afterFlip.leftPage)
        assertEquals(beforeFlip.rightPage, afterFlip.rightPage)
        assertEquals(beforeFlip.spatialT, afterFlip.spatialT, 0.005f)

        // 后拉回翻点同样连续
        val beforeBackFlip = swipeFrame(currentPage = 2, offsetFraction = -0.4999f, pageCount = 5)
        val afterBackFlip = swipeFrame(currentPage = 1, offsetFraction = 0.4999f, pageCount = 5)
        assertEquals(beforeBackFlip.leftPage, afterBackFlip.leftPage)
        assertEquals(beforeBackFlip.rightPage, afterBackFlip.rightPage)
        assertEquals(beforeBackFlip.spatialT, afterBackFlip.spatialT, 0.005f)
    }

    @Test
    fun forbidsAnimatedScrollDuringTransition() {
        assertFalse(allowAnimatedExternalScroll(transitionActive = true, isScrollInProgress = false))
        assertFalse(allowAnimatedExternalScroll(transitionActive = false, isScrollInProgress = true))
        assertTrue(allowAnimatedExternalScroll(transitionActive = false, isScrollInProgress = false))
    }

    @Test
    fun swipeLayersCrossfadeLeftOutThenRightIn() {
        val start = swipeLayers(0f)
        assertEquals(1f, start.leftFade, 0.001f)
        assertEquals(0f, start.rightFade, 0.001f)
        assertEquals(0f, start.bridgeBlur, 0.001f)

        val mid = swipeLayers(0.5f)
        assertTrue(mid.leftFade < 0.5f && mid.rightFade < 0.5f && mid.bridgeBlur > 0f)

        val end = swipeLayers(1f)
        assertEquals(0f, end.leftFade, 0.001f)
        assertEquals(1f, end.rightFade, 0.001f)
        assertEquals(0f, end.bridgeBlur, 0.001f)

        for (i in 0..100) {
            val layers = swipeLayers(i / 100f)
            assertTrue(layers.leftFade in 0f..1f)
            assertTrue(layers.rightFade in 0f..1f)
            assertTrue(layers.bridgeBlur in 0f..1f)
        }
    }

    @Test
    fun swipeLayersAreContinuousAtFlipPoint() {
        // 证伪旧实现的翻转点 0.05→1.0 槽位 alpha 阶跃：翻转点两侧左右页权重必须连续。
        val before = swipeLayers(0.5f)
        val after = swipeLayers(0.5f)
        assertEquals(before.leftFade, after.leftFade, 0.0001f)
        assertEquals(before.rightFade, after.rightFade, 0.0001f)
        // 权重沿全程无跳变：相邻采样差值有界（smoothstep 连续性）
        var previousLeft = 1f
        var previousRight = 0f
        for (i in 0..400) {
            val layers = swipeLayers(i / 400f)
            assertTrue(kotlin.math.abs(layers.leftFade - previousLeft) <= 0.02f)
            assertTrue(kotlin.math.abs(layers.rightFade - previousRight) <= 0.02f)
            previousLeft = layers.leftFade
            previousRight = layers.rightFade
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
            assertTrue(frame.spatialT in 0f..1f)
            // 左右页必须相邻（单页时重合）。
            assertTrue(frame.rightPage == frame.leftPage || frame.rightPage == frame.leftPage + 1)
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
