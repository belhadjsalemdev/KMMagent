package io.kmmagent.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class ChatResponse(
    val text: String? = null,
    val toolCalls: List<ToolCall> = emptyList(),
    val stopReason: String? = null,
    val usage: Usage? = null
) {
    fun hasToolCall(): Boolean = toolCalls.isNotEmpty()
    fun isFinished(): Boolean = stopReason != null && text != null
}

@Serializable
data class ToolCall(
    val id: String,
    val name: String,
    val args: JsonObject
)

@Serializable
data class Usage(
    val inputTokens: Int = 0,
    val outputTokens: Int = 0
)