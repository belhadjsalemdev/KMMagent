package io.kmmagent.orchestrator

import io.kmmagent.models.AgentMetrics
import io.kmmagent.models.Message

/**
 * The final outcome of [Orchestrator.run].
 */
sealed class AgentResult {

    /**
     * The agent completed the task successfully.
     *
     * @param output     The final text produced by the agent.
     * @param history    The full conversation history for this run.
     * @param metrics    Runtime metrics (iterations, tokens, duration, tools used).
     */
    data class Success(
        val output: String,
        val history: List<Message>,
        val metrics: AgentMetrics = AgentMetrics()
    ) : AgentResult()

    /**
     * The agent encountered an unrecoverable error.
     *
     * @param message  Human-readable error description.
     * @param metrics  Runtime metrics up to the point of failure (may be null if error was immediate).
     */
    data class Error(
        val message: String,
        val metrics: AgentMetrics? = null
    ) : AgentResult()
}
