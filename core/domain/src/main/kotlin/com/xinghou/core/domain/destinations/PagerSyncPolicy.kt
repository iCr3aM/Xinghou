package com.xinghou.core.domain.destinations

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
