package io.kmmagent

import io.kmmagent.api.AgentConfig
import io.kmmagent.api.AgentMode
import io.kmmagent.api.AgentTool
import io.kmmagent.api.LlmProvider
import io.kmmagent.api.MemoryStore
import io.kmmagent.api.SafetyGuard
import io.kmmagent.context.ContextManager
import io.kmmagent.context.SummarizingContextManager
import io.kmmagent.hooks.AgentHook
import io.kmmagent.memory.InMemoryStore
import io.kmmagent.models.ChatResponse
import io.kmmagent.orchestrator.AgentEvent
import io.kmmagent.orchestrator.AgentResult
import io.kmmagent.orchestrator.Orchestrator
import io.kmmagent.retry.RetryPolicy
import io.kmmagent.safety.DefaultSafetyGuard
import io.kmmagent.session.ChatSession
import io.kmmagent.session.InMemorySessionStore
import io.kmmagent.session.SessionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

/**
 * The main entry point for running an AI agent.
 *
 * Create one via [Builder] or [builder]:
 * ```kotlin
 * val agent = AgentRunner.builder()
 *     .provider(ClaudeProvider(apiKey = "..."))
 *     .tools(WebSearchTool(TavilySearchProvider(apiKey = "...")))
 *     .build()
 * ```
 *
 * ### Running modes
 * | Method | Description |
 * |--------|-------------|
 * | `run(task)` | Agentic ReAct loop — uses tools, returns final answer |
 * | `generate(prompt)` | Single LLM call, no tools, plain text output |
 * | `json(prompt)` | Single LLM call, returns structured JSON string |
 * | `stream(task)` | Like `run()` but streams [AgentEvent]s in real-time |
 * | `startChat()` | Returns a [ChatSession] for multi-turn conversation |
 */
class AgentRunner(private val config: AgentConfig) {

    // ─────────────────────────────────────────────────────────────
    // Agentic loop
    // ─────────────────────────────────────────────────────────────

    /** Run the full agentic ReAct loop and return the final result. */
    suspend fun run(task: String): AgentResult =
        Orchestrator(config).run(task)

    /** Run with a specific session to preserve conversation history. */
    suspend fun run(task: String, sessionId: String): AgentResult =
        Orchestrator(config).run(task, sessionId)

    /** Stream [AgentEvent]s from the agentic loop in real-time. */
    fun stream(task: String): Flow<AgentEvent> =
        Orchestrator(config).stream(task)

    /** Stream with a specific session. */
    fun stream(task: String, sessionId: String): Flow<AgentEvent> =
        Orchestrator(config).stream(task, sessionId)

    // ─────────────────────────────────────────────────────────────
    // Single-shot modes
    // ─────────────────────────────────────────────────────────────

    /**
     * Single LLM call — no tools, no loop. Great for text generation tasks.
     *
     * ```kotlin
     * val summary = agent.generate("Summarize this article: ...")
     * ```
     */
    suspend fun generate(prompt: String): AgentResult =
        Orchestrator(config.copy(mode = AgentMode.GENERATE)).run(prompt)

    /**
     * Single LLM call that returns structured JSON.
     * Optionally provide a [schema] string (JSON Schema) to guide the model.
     *
     * ```kotlin
     * val result = agent.json(
     *     prompt = "Extract name, age, and city from: John, 30, New York",
     *     schema = """{"type":"object","properties":{"name":{"type":"string"},...}}"""
     * )
     * ```
     */
    suspend fun json(prompt: String, schema: String? = null): AgentResult =
        Orchestrator(config.copy(mode = AgentMode.JSON, jsonSchema = schema)).run(prompt)

    /**
     * Stream a single-shot generation (GENERATE mode) as token events.
     */
    fun streamGenerate(prompt: String): Flow<AgentEvent> =
        Orchestrator(config.copy(mode = AgentMode.GENERATE)).stream(prompt)

    // ─────────────────────────────────────────────────────────────
    // Multi-turn chat
    // ─────────────────────────────────────────────────────────────

    /**
     * Start a persistent [ChatSession] with optional [systemPrompt] override.
     * Each [ChatSession.send] / [ChatSession.stream] call maintains conversation history.
     *
     * ```kotlin
     * val chat = agent.startChat()
     * val r1 = chat.send("Hello!")
     * val r2 = chat.send("What did I just say?")  // remembers context
     * ```
     */
    fun startChat(systemPrompt: String? = null): ChatSession {
        val chatConfig = if (systemPrompt != null) config.copy(systemPrompt = systemPrompt)
                         else config
        return ChatSession(chatConfig)
    }

    // ─────────────────────────────────────────────────────────────
    // Builder
    // ─────────────────────────────────────────────────────────────

    class Builder {
        private var provider: LlmProvider? = null
        private var tools: List<AgentTool> = emptyList()
        private var memory: MemoryStore = InMemoryStore()
        private var safety: SafetyGuard = DefaultSafetyGuard()
        private var systemPrompt: String = AgentConfig.DEFAULT_SYSTEM_PROMPT
        private var maxIterations: Int = 20
        private var maxTokensPerTurn: Int = 4096
        private var retryPolicy: RetryPolicy = RetryPolicy()
        private var hooks: List<AgentHook> = emptyList()
        private var sessionStore: SessionStore = InMemorySessionStore()
        private var contextManager: ContextManager = SummarizingContextManager()
        private var toolApprovalHandler: (suspend (String, JsonObject) -> Boolean)? = null
        private var mode: AgentMode = AgentMode.REACT
        private var jsonSchema: String? = null
        private var onToolCall: ((String, JsonObject) -> Unit)? = null
        private var onLlmResponse: ((ChatResponse) -> Unit)? = null

        fun provider(provider: LlmProvider) = apply { this.provider = provider }
        fun tools(vararg tools: AgentTool) = apply { this.tools = tools.toList() }
        fun tools(tools: List<AgentTool>) = apply { this.tools = tools }
        fun memory(memory: MemoryStore) = apply { this.memory = memory }
        fun safety(safety: SafetyGuard) = apply { this.safety = safety }
        fun systemPrompt(prompt: String) = apply { this.systemPrompt = prompt }
        fun maxIterations(max: Int) = apply { this.maxIterations = max }
        fun maxTokensPerTurn(tokens: Int) = apply { this.maxTokensPerTurn = tokens }
        fun retryPolicy(retryPolicy: RetryPolicy) = apply { this.retryPolicy = retryPolicy }
        fun hooks(vararg hooks: AgentHook) = apply { this.hooks = hooks.toList() }
        fun hooks(hooks: List<AgentHook>) = apply { this.hooks = hooks }
        fun sessionStore(sessionStore: SessionStore) = apply { this.sessionStore = sessionStore }
        fun contextManager(contextManager: ContextManager) = apply { this.contextManager = contextManager }
        fun toolApprovalHandler(handler: suspend (String, JsonObject) -> Boolean) = apply {
            this.toolApprovalHandler = handler
        }
        /** Set the default execution mode for this agent. */
        fun mode(mode: AgentMode) = apply { this.mode = mode }
        /** Provide a JSON Schema to guide structured output (used with [AgentMode.JSON]). */
        fun jsonSchema(schema: String) = apply { this.jsonSchema = schema; this.mode = AgentMode.JSON }

        @Deprecated("Use hooks instead.")
        fun onToolCall(callback: (String, JsonObject) -> Unit) = apply { this.onToolCall = callback }
        @Deprecated("Use hooks instead.")
        fun onLlmResponse(callback: (ChatResponse) -> Unit) = apply { this.onLlmResponse = callback }

        fun build(): AgentRunner {
            val provider = provider ?: throw IllegalStateException("Provider is required. Call .provider(...) on the Builder.")
            return AgentRunner(
                AgentConfig(
                    provider = provider,
                    tools = tools,
                    memory = memory,
                    safety = safety,
                    systemPrompt = systemPrompt,
                    maxIterations = maxIterations,
                    maxTokensPerTurn = maxTokensPerTurn,
                    retryPolicy = retryPolicy,
                    hooks = hooks,
                    sessionStore = sessionStore,
                    contextManager = contextManager,
                    toolApprovalHandler = toolApprovalHandler,
                    mode = mode,
                    jsonSchema = jsonSchema,
                    onToolCall = onToolCall,
                    onLlmResponse = onLlmResponse
                )
            )
        }
    }

    companion object {
        fun builder() = Builder()
    }
}
