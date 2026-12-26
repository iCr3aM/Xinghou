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

    @Test
    fun localSwipeSettleReportsLocalPageInsteadOfPullingBackToStaleSelection() {
        // 从 b 滑到 a：停稳瞬间 selectedId 仍是旧页 b，不得用旧 selectedId 拉回 b
        val decision = decidePagerSync(
            ids = ids,
            selectedId = "b",
            settledPage = 0,
            isScrollInProgress = false,
            pendingLocalId = null,
            localBaseSelectedId = null,
            previousSettledId = "b",
        )
        assertEquals(PagerSyncDecision.ReportLocal("a"), decision)
    }

    @Test
    fun staleSelectedIdEchoDuringPendingDoesNotOscillate() {
        // 已上报本地页 a，仓库回写尚未到达，旧 selectedId b 必须被忽略
        val stale = decidePagerSync(
            ids = ids,
            selectedId = "b",
            settledPage = 0,
            isScrollInProgress = false,
            pendingLocalId = "a",
            localBaseSelectedId = "b",
            previousSettledId = "a",
        )
        assertEquals(PagerSyncDecision.None, stale)
        // 仓库回写到达 a 后清除待回写标记
        val caughtUp = decidePagerSync(
            ids = ids,
            selectedId = "a",
            settledPage = 0,
            isScrollInProgress = false,
            pendingLocalId = "a",
            localBaseSelectedId = "b",
            previousSettledId = "a",
        )
        assertEquals(PagerSyncDecision.ClearPending, caughtUp)
    }

    @Test
    fun externalSelectionScrollsEvenWhileLocalEchoPending() {
        val decision = decidePagerSync(
            ids = ids,
            selectedId = "c",
            settledPage = 0,
            isScrollInProgress = false,
            pendingLocalId = "a",
            localBaseSelectedId = "b",
            previousSettledId = "a",
        )
        assertEquals(PagerSyncDecision.ScrollTo(2), decision)
    }

    @Test
    fun externalSelectionStillScrollsWhenNoPending() {
        val decision = decidePagerSync(
            ids = ids,
            selectedId = "c",
            settledPage = 0,
            isScrollInProgress = false,
            pendingLocalId = null,
            localBaseSelectedId = null,
            previousSettledId = "a",
        )
        assertEquals(PagerSyncDecision.ScrollTo(2), decision)
    }

    @Test
    fun noDecisionWhileScrollingOrRemovedSelection() {
        assertEquals(
            PagerSyncDecision.None,
            decidePagerSync(ids, "c", settledPage = 0, isScrollInProgress = true, previousSettledId = "a"),
        )
        assertEquals(
            PagerSyncDecision.None,
            decidePagerSync(ids, "removed", settledPage = 1, isScrollInProgress = false, previousSettledId = "b"),
        )
    }

    @Test
    fun settledPageAdvancingWhileStillScrollingMustNotOverwriteBaseline() {
        // 时序：拖拽中 settledPage 已提前变成新页 a，随后松手停稳——不得被误判为外部选中而拉回 b
        val duringScroll = decidePagerSync(ids, "b", settledPage = 0, isScrollInProgress = true, previousSettledId = "b")
        assertEquals(PagerSyncDecision.None, duringScroll)
        val baseline = nextPreviousSettledId("b", "a", isScrollInProgress = true)
        assertEquals("b", baseline)
        val onSettle = decidePagerSync(ids, "b", settledPage = 0, isScrollInProgress = false, previousSettledId = baseline)
        assertEquals(PagerSyncDecision.ReportLocal("a"), onSettle)
        // 非滚动期才允许更新基线
        assertEquals("a", nextPreviousSettledId("b", "a", isScrollInProgress = false))
    }

    @Test
    fun fullSwipeTimelineNeverScrollsBackToOldPage() {
        // 还原一轮完整时序：拖拽中 → 停稳 a → 旧 selectedId b → 回写 a
        val timeline = listOf(
            decidePagerSync(ids, "b", settledPage = 1, isScrollInProgress = true, previousSettledId = "b"),
            decidePagerSync(ids, "b", settledPage = 0, isScrollInProgress = false, previousSettledId = "b"),
            decidePagerSync(ids, "b", settledPage = 0, isScrollInProgress = false, pendingLocalId = "a", localBaseSelectedId = "b", previousSettledId = "a"),
            decidePagerSync(ids, "a", settledPage = 0, isScrollInProgress = false, pendingLocalId = "a", localBaseSelectedId = "b", previousSettledId = "a"),
        )
        assertEquals(
            listOf(
                PagerSyncDecision.None,
                PagerSyncDecision.ReportLocal("a"),
                PagerSyncDecision.None,
                PagerSyncDecision.ClearPending,
            ),
            timeline,
        )
        assertEquals(0, timeline.count { it is PagerSyncDecision.ScrollTo })
    }
}
