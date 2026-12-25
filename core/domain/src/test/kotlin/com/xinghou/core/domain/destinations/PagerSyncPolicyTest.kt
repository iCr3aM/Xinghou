package com.xinghou.core.domain.destinations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PagerSyncPolicyTest {

    private val ids = listOf("a", "b", "c")

    @Test
    fun returnsTargetWhenSelectedDiffersAndNotScrolling() {
        assertEquals(2, resolvePagerTarget(ids, "c", settledPage = 0, isScrollInProgress = false))
        assertEquals(0, resolvePagerTarget(ids, "a", settledPage = 2, isScrollInProgress = false))
        assertEquals(1, resolvePagerTarget(ids, "b", settledPage = 0, isScrollInProgress = false))
    }

    @Test
    fun returnsNullWhileScrolling() {
        assertNull(resolvePagerTarget(ids, "c", settledPage = 0, isScrollInProgress = true))
    }

    @Test
    fun returnsNullWhenAlreadyOnSettledPage() {
        assertNull(resolvePagerTarget(ids, "a", settledPage = 0, isScrollInProgress = false))
        assertNull(resolvePagerTarget(ids, "b", settledPage = 1, isScrollInProgress = false))
    }

    @Test
    fun returnsNullWhenIdsEmptyOrSelectedMissing() {
        assertNull(resolvePagerTarget(emptyList(), "a", settledPage = 0, isScrollInProgress = false))
        assertNull(resolvePagerTarget(ids, "removed", settledPage = 1, isScrollInProgress = false))
    }
}
