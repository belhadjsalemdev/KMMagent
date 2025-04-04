package io.kmmagent.api

/**
 * Execution mode for the agent. Controls how the agent reasons, plans, and responds.
 */
enum class AgentMode {
    /**
     * Default ReAct loop — reason and act using tools until the task is done.
     */
    REACT,

    /**
     * Extended thinking mode — the model reasons step-by-step inside `<think>…</think>` tags
     * before each action. Thinking blocks are emitted as [io.kmmagent.orchestrator.AgentEvent.Thinking].
     */
    THINK,

    /**
     * Plan-first mode — the model writes a `<plan>…</plan>` before executing.
     * Plan blocks are emitted as [io.kmmagent.orchestrator.AgentEvent.Planning].
     */
    PLAN,

    /**
     * Single-call generation — one LLM call with no tools or agentic loop.
     * Use [io.kmmagent.AgentRunner.generate] for a simpler API.
     */
    GENERATE,

    /**
     * Structured JSON output — forces the model to respond with valid JSON only.
     * Use [io.kmmagent.AgentRunner.json] for a simpler API, optionally supplying a JSON schema.
     */
    JSON
}
