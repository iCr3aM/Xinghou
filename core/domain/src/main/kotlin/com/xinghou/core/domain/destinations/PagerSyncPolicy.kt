package com.xinghou.core.domain.destinations

/**
 * 首页分页同步决策：以分页停稳页为本地翻页唯一来源，外部选中才驱动滚动，
 * 避免「停稳写回仓库」与「selectedId 变化拉回分页」异步竞态造成往返振荡。
 */
sealed interface PagerSyncDecision {
    /** 用户本地翻页刚停稳：上报该页并进入待回写状态，不反向滚动。 */
    data class ReportLocal(val pageId: String) : PagerSyncDecision

    /** 仓库选中已追上本地页，清除待回写标记。 */
    data object ClearPending : PagerSyncDecision

    /** 外部选中（Dock/管理页返回/删除当前项等）需要滚动到目标页。 */
    data class ScrollTo(val pageIndex: Int) : PagerSyncDecision

    /** 保持现状。 */
    data object None : PagerSyncDecision
}

fun decidePagerSync(
    ids: List<String>,
    selectedId: String,
    settledPage: Int,
    isScrollInProgress: Boolean,
    pendingLocalId: String? = null,
    localBaseSelectedId: String? = null,
    previousSettledId: String? = null,
): PagerSyncDecision {
    val settledId = ids.getOrNull(settledPage) ?: return PagerSyncDecision.None
    // 本地翻页停稳：停稳页与仓库选中不同且停稳页已变化，先上报，禁止用旧 selectedId 拉回。
    if (!isScrollInProgress && settledId != selectedId && settledId != previousSettledId) {
        return PagerSyncDecision.ReportLocal(settledId)
    }
    if (pendingLocalId != null) {
        if (selectedId == pendingLocalId || selectedId == settledId) return PagerSyncDecision.ClearPending
        if (selectedId == localBaseSelectedId) return PagerSyncDecision.None
        if (!isScrollInProgress) {
            val target = ids.indexOf(selectedId)
            if (target >= 0 && target != settledPage) return PagerSyncDecision.ScrollTo(target)
        }
        return PagerSyncDecision.None
    }
    if (isScrollInProgress || selectedId == settledId) return PagerSyncDecision.None
    val target = ids.indexOf(selectedId)
    if (target < 0 || target == settledPage) return PagerSyncDecision.None
    return PagerSyncDecision.ScrollTo(target)
}

/**
 * 首页分页外部同步：仅在非滚动中、选中项存在且与当前停稳页不同时返回目标页索引；
 * 滚动中不抢方向，删除当前项（选中不在列表）返回 null 由调用方回退。
 */
fun resolvePagerTarget(
    ids: List<String>,
    selectedId: String,
    settledPage: Int,
    isScrollInProgress: Boolean,
): Int? {
    if (ids.isEmpty() || isScrollInProgress) return null
    val targetIndex = ids.indexOf(selectedId)
    if (targetIndex < 0 || targetIndex == settledPage) return null
    return targetIndex
}
