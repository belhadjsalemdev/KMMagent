package io.kmmagent.models

/**
 * Runtime metrics collected during agent execution.
 *
 * Attached to every [io.kmmagent.orchestrator.AgentResult.Success],
 * [io.kmmagent.orchestrator.AgentResult.Error], and
 * [io.kmmagent.orchestrator.AgentEvent.Done].
 */
data class AgentMetrics(
    /** How many LLM call iterations were performed. */
    val iterationCount: Int = 0,
    /** Total number of tool calls executed. */
    val toolCallCount: Int = 0,
    /** Total input (prompt) tokens across all LLM calls. */
    val totalInputTokens: Int = 0,
    /** Total output (completion) tokens across all LLM calls. */
    val totalOutputTokens: Int = 0,
    /** Wall-clock duration from agent start to finish in milliseconds. */
    val durationMs: Long = 0L,
    /** Ordered list of tool names that were called (may contain duplicates). */
    val toolsUsed: List<String> = emptyList(),
    /** The [io.kmmagent.api.AgentMode] name used for this run. */
    val mode: String = "REACT"
) {
    /** Convenience: total tokens (input + output). */
    val totalTokens: Int get() = totalInputTokens + totalOutputTokens
}
