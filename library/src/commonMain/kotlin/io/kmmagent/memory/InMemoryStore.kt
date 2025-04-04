package io.kmmagent.memory

import io.kmmagent.api.MemoryStore
import io.kmmagent.models.MemoryEntry

class InMemoryStore : MemoryStore {
    private val entries = mutableListOf<MemoryEntry>()

    override suspend fun append(entry: MemoryEntry) {
        entries.add(entry.copy(id = entries.size.toLong() + 1))
    }

    override suspend fun getHistory(limit: Int): List<MemoryEntry> {
        return entries.takeLast(limit)
    }

    override suspend fun search(query: String, topK: Int): List<MemoryEntry> {
        return entries
            .filter { it.content.contains(query, ignoreCase = true) }
            .takeLast(topK)
    }

    override suspend fun clear() {
        entries.clear()
    }
}