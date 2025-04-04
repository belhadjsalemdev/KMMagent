package io.kmmagent.session

import io.kmmagent.models.Message

data class AgentSession(
    val id: String,
    val history: List<Message> = emptyList(),
    val metadata: Map<String, String> = emptyMap(),
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)
