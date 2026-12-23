package com.xinghou.core.data

import android.content.Context
import com.xinghou.core.domain.repository.KnowledgeRepository
import com.xinghou.core.model.KnowledgeEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class OfflineKnowledgeRepository(
    context: Context,
    json: Json,
) : KnowledgeRepository {
    private val entriesFlow = MutableStateFlow<List<KnowledgeEntry>>(emptyList())

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val catalog = CatalogAssetLoader.load(context, json)
            entriesFlow.value = catalog.knowledge.map {
                KnowledgeEntry(
                    id = it.id,
                    title = it.title,
                    subtitle = it.subtitle,
                    body = it.body,
                    relatedBodyId = it.relatedBodyId,
                )
            }
        }
    }

    override fun observeEntries(): Flow<List<KnowledgeEntry>> = entriesFlow
}
