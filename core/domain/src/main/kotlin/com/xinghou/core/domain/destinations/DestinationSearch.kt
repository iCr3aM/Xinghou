package com.xinghou.core.domain.destinations

import com.xinghou.core.model.CelestialBody

enum class SearchScope { ALL, SAVED, FEATURED }

data class SearchHit(val body: CelestialBody, val score: Int)

/**
 * 统一目的地搜索兼容入口：归一化规则保留，查询委托 [DestinationSearchIndex]。
 * 页面应持有 remember 的索引并走防抖异步查询。
 */
object DestinationSearch {
    fun normalize(raw: String): String = normalizeText(raw)

    fun search(
        bodies: List<CelestialBody>,
        query: String,
        scope: SearchScope = SearchScope.ALL,
        savedIds: Set<String> = emptySet(),
        featuredIds: Set<String> = emptySet(),
    ): List<SearchHit> =
        DestinationSearchIndex.build(bodies).search(query, scope, savedIds, featuredIds)
}
