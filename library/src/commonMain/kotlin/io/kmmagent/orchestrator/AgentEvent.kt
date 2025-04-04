package io.kmmagent.orchestrator

import io.kmmagent.models.AgentMetrics
import io.kmmagent.models.ChatRequest
import io.kmmagent.models.SearchResult
import kotlinx.serialization.json.JsonObject

/**
 * Events emitted by [Orchestrator.stream] so callers can observe exactly what the
 * agent is doing in real-time (thinking, planning, tool calls, search results, etc.).
 */
sealed class AgentEvent {

    // ─────────────────────────────────────────────────────────
    // Lifecycle
    // ─────────────────────────────────────────────────────────

    /** Emitted once at the very start of a run. */
    data class Start(val task: String, val mode: String = "REACT") : AgentEvent()

    /** Emitted at the start of each agentic iteration. */
    data class Iteration(val number: Int, val maxIterations: Int) : AgentEvent()

    /** Emitted before each LLM call (useful for debugging). */
    data class LlmRequest(val request: ChatRequest) : AgentEvent()

    /** Emitted when the final response is complete. Includes runtime metrics. */
    data class Done(val output: String = "", val metrics: AgentMetrics? = null) : AgentEvent()

    /** Emitted on unrecoverable errors. */
    data class Error(val message: String) : AgentEvent()

    // ─────────────────────────────────────────────────────────
    // Reasoning & planning (THINK / PLAN modes)
    // ─────────────────────────────────────────────────────────

    /** Emitted for each `<think>…</think>` block found in the model's response. */
    data class Thinking(val content: String) : AgentEvent()

    /** Emitted for each `<plan>…</plan>` block found in the model's response. */
    data class Planning(val plan: String) : AgentEvent()

    // ─────────────────────────────────────────────────────────
    // Tool execution
    // ─────────────────────────────────────────────────────────

    /** Emitted just before a tool starts executing. */
    data class ToolExecuting(val toolName: String, val args: JsonObject) : AgentEvent()

    /** Emitted after a tool finishes executing. */
    data class ToolCompleted(
        val toolName: String,
        val result: String,
        val durationMs: Long = 0L,
        val isError: Boolean = false
    ) : AgentEvent()

    /** Emitted when a tool requires explicit user approval before execution. */
    data class ToolApprovalRequired(
        val toolName: String,
        val args: JsonObject,
        val toolCallId: String
    ) : AgentEvent()

    // ─────────────────────────────────────────────────────────
    // Web search observability
    // ─────────────────────────────────────────────────────────

    /** Emitted when a web search is initiated. */
    data class Searching(val query: String) : AgentEvent()

    /** Emitted with the results of a web search. */
    data class SearchResults(val query: String, val results: List<SearchResult>) : AgentEvent()

    // ─────────────────────────────────────────────────────────
    // Text streaming
    // ─────────────────────────────────────────────────────────

    /** A token (or word) of the final text response. */
    data class Token(val text: String) : AgentEvent()

    // ─────────────────────────────────────────────────────────
    // Legacy / backward-compatible names
    // ─────────────────────────────────────────────────────────

    /** @deprecated Use [ToolExecuting] instead. */
    data class ToolCall(
        val toolName: String,
        val args: JsonObject,
        val toolCallId: String? = null
    ) : AgentEvent()

    /** @deprecated Use [ToolCompleted] instead. */
    data class ToolResult(val result: String) : AgentEvent()
}
