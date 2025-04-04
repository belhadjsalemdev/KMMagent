package io.kmmagent.models

import kotlinx.serialization.json.JsonObject

sealed class ChatChunk {
    data class TextDelta(val text: String) : ChatChunk()
    data class ToolCallDelta(
        val toolName: String,
        val args: JsonObject,
        val toolCallId: String? = null
    ) : ChatChunk()
    data object Done : ChatChunk()
}
