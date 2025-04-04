package io.kmmagent.models

import kotlinx.serialization.Serializable

@Serializable
data class ChatRequest(
    val messages: List<Message>,
    val tools: List<ToolSchema> = emptyList(),
    val systemPrompt: String? = null,
    val maxTokens: Int = 4096,
    val temperature: Float = 0.7f,
    val stopSequences: List<String> = emptyList()
)