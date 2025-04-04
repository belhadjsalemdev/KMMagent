package io.kmmagent.api

import io.kmmagent.context.ContextManager
import io.kmmagent.context.SlidingWindowContextManager
import io.kmmagent.hooks.AgentHook
import io.kmmagent.memory.InMemoryStore
import io.kmmagent.models.ChatResponse
import io.kmmagent.retry.RetryPolicy
import io.kmmagent.safety.DefaultSafetyGuard
import io.kmmagent.session.InMemorySessionStore
import io.kmmagent.session.SessionStore
import kotlinx.serialization.json.JsonObject

data class AgentConfig(
    // ── Core ──────────────────────────────────────────────────────────────────
    val provider: LlmProvider,
    val tools: List<AgentTool> = emptyList(),
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,

    // ── Mode ──────────────────────────────────────────────────────────────────
    /** Execution mode — controls reasoning style and output format. */
    val mode: AgentMode = AgentMode.REACT,
    /**
     * Optional JSON schema string (used only when [mode] == [AgentMode.JSON]).
     * Injected into the system prompt so the model knows the expected structure.
     */
    val jsonSchema: String? = null,

    // ── Limits ────────────────────────────────────────────────────────────────
    val maxIterations: Int = 20,
    val maxTokensPerTurn: Int = 4096,

    // ── Infrastructure ────────────────────────────────────────────────────────
    val memory: MemoryStore = InMemoryStore(),
    val safety: SafetyGuard = DefaultSafetyGuard(),
    val retryPolicy: RetryPolicy = RetryPolicy(),
    val hooks: List<AgentHook> = emptyList(),
    val sessionStore: SessionStore = InMemorySessionStore(),
    val contextManager: ContextManager = SlidingWindowContextManager(),

    // ── Tool approval ─────────────────────────────────────────────────────────
    /**
     * Called when a tool with [AgentTool.requiresApproval] == `true` is about to execute.
     * Return `true` to allow, `false` to block.
     */
    val toolApprovalHandler: (suspend (toolName: String, args: JsonObject) -> Boolean)? = null,

    // ── Legacy callbacks (prefer hooks) ───────────────────────────────────────
    @Deprecated("Use hooks instead.")
    val onToolCall: ((String, JsonObject) -> Unit)? = null,
    @Deprecated("Use hooks instead.")
    val onLlmResponse: ((ChatResponse) -> Unit)? = null
) {
    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "You are a helpful AI agent. Use available tools to complete tasks."
    }
}
