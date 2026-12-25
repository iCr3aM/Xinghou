package com.xinghou.core.domain.destinations

import com.xinghou.core.model.CelestialBody

data class PreviewEntry(val minuteBucket: Long, val body: CelestialBody)

/**
 * 搜索结果卡片展示体选择：已添加取实时值；未添加优先用同一分钟桶的新鲜预览；
 * 预览缺失或过期时回退目录静态值。
 */
fun selectCardDisplayBody(
    base: CelestialBody,
    liveSavedById: Map<String, CelestialBody>,
    previewsById: Map<String, PreviewEntry>,
    currentMinuteBucket: Long,
    isSaved: Boolean,
): CelestialBody {
    if (isSaved) return liveSavedById[base.id] ?: base
    val preview = previewsById[base.id]
    return if (preview != null && preview.minuteBucket == currentMinuteBucket) preview.body else base
}

/** 搜索状态下需要实时预览的前若干条非已添加结果。 */
fun previewTargetIds(
    filtered: List<CelestialBody>,
    savedIds: Set<String> = emptySet(),
    limit: Int = 16,
): List<String> {
    if (limit <= 0) return emptyList()
    return filtered.asSequence()
        .map { it.id }
        .filter { it !in savedIds }
        .distinct()
        .take(limit)
        .toList()
}
