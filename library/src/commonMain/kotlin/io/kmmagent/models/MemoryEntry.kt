package io.kmmagent.models

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.Serializable

@Serializable
data class MemoryEntry(
    val id: Long = 0,
    val type: EntryType,
    val content: String,
    val timestamp: Long = 0L,
    val metadata: Map<String, String> = emptyMap()
) {
    @Serializable
    enum class EntryType {
        USER_MESSAGE,
        ASSISTANT_MESSAGE,
        TOOL_USE,
        TOOL_RESULT
    }

    companion object {
        private var nextId = 0L
        fun userMessage(content: String) = MemoryEntry(
            id = ++nextId,
            type = EntryType.USER_MESSAGE,
            content = content
        )
        fun assistantMessage(content: String) = MemoryEntry(
            id = ++nextId,
            type = EntryType.ASSISTANT_MESSAGE,
            content = content
        )
        fun toolUse(toolCall: ToolCall, result: ToolResult) = MemoryEntry(
            id = ++nextId,
            type = EntryType.TOOL_USE,
            content = "Tool: ${toolCall.name}, Args: ${toolCall.args}",
            metadata = mapOf("result" to result.output)
        )
    }
}