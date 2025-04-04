package io.kmmagent.hooks

import io.kmmagent.models.ChatRequest
import io.kmmagent.models.ChatResponse
import io.kmmagent.models.ToolCall
import io.kmmagent.models.ToolResult
import kotlinx.serialization.json.JsonObject

sealed class HookEvent {
    data class SessionStart(val sessionId: String?, val task: String) : HookEvent()
    data class SessionEnd(val sessionId: String?, val task: String, val output: String?) : HookEvent()
    data class PreToolUse(val toolCall: ToolCall) : HookEvent()
    data class PostToolUse(val toolCall: ToolCall, val result: ToolResult) : HookEvent()
    data class PreLlmCall(val request: ChatRequest) : HookEvent()
    data class PostLlmCall(val request: ChatRequest, val response: ChatResponse) : HookEvent()
    data class Stop(val reason: String) : HookEvent()
}

sealed class HookAction {
    data object Continue : HookAction()
    data class Block(val reason: String) : HookAction()
    data class Modify(val args: JsonObject) : HookAction()
}

fun interface AgentHook {
    suspend fun onEvent(event: HookEvent): HookAction
}
