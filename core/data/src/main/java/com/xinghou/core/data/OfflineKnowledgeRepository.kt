package com.xinghou.core.data

import android.content.Context
import com.xinghou.core.domain.repository.KnowledgeRepository
import com.xinghou.core.model.KnowledgeEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json

class OfflineKnowledgeRepository(
    context: Context,
    json: Json,
) : KnowledgeRepository {
    private val catalog = CatalogAssetLoader.load(context, json)
    private val entriesFlow: StateFlow<List<KnowledgeEntry>> =
        MutableStateFlow(catalog.knowledge.map {
            KnowledgeEntry(
                id = it.id,
                title = it.title,
                subtitle = it.subtitle,
                body = it.body,
                relatedBodyId = it.relatedBodyId,
            )
        })

    override fun observeEntries(): Flow<List<KnowledgeEntry>> = entriesFlow
}