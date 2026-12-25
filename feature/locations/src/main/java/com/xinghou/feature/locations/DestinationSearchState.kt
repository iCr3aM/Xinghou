package com.xinghou.feature.locations

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.xinghou.core.domain.destinations.DestinationSearchIndex
import com.xinghou.core.domain.destinations.PreviewEntry
import com.xinghou.core.domain.destinations.SearchScope
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.CelestialBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

@Composable
internal fun rememberSearchIndex(bodies: List<CelestialBody>): DestinationSearchIndex =
    remember(bodies) { DestinationSearchIndex.build(bodies) }

/** 搜索索引防抖查询：空查询立即返回空列表，输入变化自动取消旧请求。 */
@Composable
internal fun rememberDestinationSearchResults(
    index: DestinationSearchIndex,
    query: String,
    scope: SearchScope,
    savedIds: Set<String>,
    featuredIds: Set<String>,
    debounceMillis: Long = 120L,
): State<List<CelestialBody>> =
    produceState(initialValue = emptyList(), index, query, scope, savedIds, featuredIds, debounceMillis) {
        if (query.isBlank()) {
            value = emptyList()
            return@produceState
        }
        delay(debounceMillis)
        val hits = withContext(Dispatchers.Default) {
            index.search(query, scope, savedIds, featuredIds)
        }
        value = hits.map { it.body }
    }

/** 搜索前 16 条非已添加结果的分钟级实时预览：并发上限 4，同一分钟桶内不重复计算。 */
@Composable
internal fun rememberSearchPreviewBodies(
    weatherRepository: WeatherRepository,
    targetIds: List<String>,
    query: String,
): Map<String, PreviewEntry> {
    val previews = remember { mutableStateMapOf<String, PreviewEntry>() }
    val minuteBucket = System.currentTimeMillis() / 60_000L
    produceState(initialValue = Unit, targetIds, query, minuteBucket) {
        if (query.isBlank()) {
            previews.clear()
            return@produceState
        }
        val bucket = System.currentTimeMillis() / 60_000L
        val pending = targetIds.filter { id ->
            val existing = previews[id]
            existing == null || existing.minuteBucket != bucket
        }
        if (pending.isEmpty()) return@produceState
        val semaphore = Semaphore(4)
        val computed = withContext(Dispatchers.Default) {
            pending.map { id ->
                async {
                    val body = semaphore.withPermit {
                        weatherRepository.computeBodyWeather(id, System.currentTimeMillis())
                    }
                    if (body == null) null else id to PreviewEntry(bucket, body)
                }
            }.awaitAll().filterNotNull()
        }
        computed.forEach { (id, entry) -> previews[id] = entry }
    }
    return previews
}
