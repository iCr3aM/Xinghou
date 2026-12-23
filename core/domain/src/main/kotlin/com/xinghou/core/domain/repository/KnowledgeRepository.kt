package com.xinghou.core.domain.repository

import com.xinghou.core.model.KnowledgeEntry
import kotlinx.coroutines.flow.Flow

interface KnowledgeRepository {
    fun observeEntries(): Flow<List<KnowledgeEntry>>
}