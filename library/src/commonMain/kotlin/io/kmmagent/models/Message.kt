package io.kmmagent.models

import kotlinx.serialization.Serializable

@Serializable
sealed class Message {
    abstract val role: String
    abstract val content: String

    @Serializable
    data class User(override val content: String) : Message() {
        override val role: String = "user"
    }

    @Serializable
    data class Assistant(
        override val content: String,
        val toolCalls: List<ToolCall> = emptyList()
    ) : Message() {
        override val role: String = "assistant"
    }

    @Serializable
    data class Tool(
        override val content: String,
        val toolCallId: String
    ) : Message() {
        override val role: String = "tool"
    }

    @Serializable
    data class System(override val content: String) : Message() {
        override val role: String = "system"
    }

    companion object {
        fun user(content: String) = User(content)
        fun assistant(content: String, toolCalls: List<ToolCall> = emptyList()) = Assistant(content, toolCalls)
        fun tool(toolCallId: String, content: String) = Tool(content, toolCallId)
        fun system(content: String) = System(content)
    }
}
