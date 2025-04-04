package io.kmmagent.api

import io.kmmagent.models.MemoryEntry

interface MemoryStore {
    suspend fun append(entry: MemoryEntry)
    suspend fun getHistory(limit: Int = 50): List<MemoryEntry>
    suspend fun search(query: String, topK: Int = 5): List<MemoryEntry>
    suspend fun clear()
}