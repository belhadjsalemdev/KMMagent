package io.kmmagent.orchestrator

import io.kmmagent.api.AgentConfig
import io.kmmagent.api.AgentMode
import io.kmmagent.api.AgentTool
import io.kmmagent.exceptions.MaxIterationsException
import io.kmmagent.exceptions.ToolExecutionException
import io.kmmagent.hooks.HookAction
import io.kmmagent.hooks.HookEvent
import io.kmmagent.models.*
import io.kmmagent.retry.withRetry
import io.kmmagent.session.AgentSession
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlin.time.TimeSource

class Orchestrator(private val config: AgentConfig) {

    // ─────────────────────────────────────────────────────────
    // Public API
    // ─────────────────────────────────────────────────────────

    suspend fun run(task: String, sessionId: String? = null): AgentResult {
        val startMark = TimeSource.Monotonic.markNow()
        val tracker = MetricsTracker(config.mode.name)
        return when (config.mode) {
            AgentMode.GENERATE -> runGenerate(task, tracker, startMark)
            AgentMode.JSON -> runJson(task, tracker, startMark)
            else -> runAgenticLoop(task, sessionId, tracker, startMark)
        }
    }

    fun stream(task: String, sessionId: String? = null): Flow<AgentEvent> = flow {
        val startMark = TimeSource.Monotonic.markNow()
        val tracker = MetricsTracker(config.mode.name)
        emit(AgentEvent.Start(task, config.mode.name))

        when (config.mode) {
            AgentMode.GENERATE, AgentMode.JSON -> {
                val systemPrompt = if (config.mode == AgentMode.JSON) buildJsonSystemPrompt() else config.systemPrompt
                val request = ChatRequest(
                    messages = listOf(Message.user(task)),
                    systemPrompt = systemPrompt,
                    maxTokens = config.maxTokensPerTurn
                )
                emit(AgentEvent.LlmRequest(request))
                val sb = StringBuilder()
                try {
                    config.provider.stream(request).collect { chunk ->
                        if (chunk is ChatChunk.TextDelta) {
                            sb.append(chunk.text)
                            emit(AgentEvent.Token(chunk.text))
                        }
                    }
                    tracker.iterationCount = 1
                    val output = if (config.mode == AgentMode.JSON) extractJson(sb.toString()) else sb.toString()
                    emit(AgentEvent.Done(output, tracker.build(startMark)))
                } catch (e: Exception) {
                    emit(AgentEvent.Error("Provider error: ${e.message}"))
                    emit(AgentEvent.Done("", tracker.build(startMark)))
                }
            }
            else -> streamAgenticLoop(task, sessionId, tracker, startMark)
        }
    }

    // ─────────────────────────────────────────────────────────
    // Non-loop modes
    // ─────────────────────────────────────────────────────────

    private suspend fun runGenerate(
        task: String,
        tracker: MetricsTracker,
        startMark: kotlin.time.TimeMark
    ): AgentResult {
        val request = ChatRequest(
            messages = listOf(Message.user(task)),
            systemPrompt = config.systemPrompt,
            maxTokens = config.maxTokensPerTurn
        )
        return try {
            val response = withRetry(config.retryPolicy) { config.provider.chat(request) }
            tracker.iterationCount = 1
            tracker.addTokens(response.usage)
            val output = response.text ?: ""
            AgentResult.Success(
                output = output,
                history = listOf(Message.user(task), Message.assistant(output)),
                metrics = tracker.build(startMark)
            )
        } catch (e: Exception) {
            AgentResult.Error("Provider error: ${e.message}", tracker.build(startMark))
        }
    }

    private suspend fun runJson(
        task: String,
        tracker: MetricsTracker,
        startMark: kotlin.time.TimeMark
    ): AgentResult {
        val request = ChatRequest(
            messages = listOf(Message.user(task)),
            systemPrompt = buildJsonSystemPrompt(),
            maxTokens = config.maxTokensPerTurn
        )
        return try {
            val response = withRetry(config.retryPolicy) { config.provider.chat(request) }
            tracker.iterationCount = 1
            tracker.addTokens(response.usage)
            val output = extractJson(response.text ?: "")
            AgentResult.Success(
                output = output,
                history = listOf(Message.user(task), Message.assistant(output)),
                metrics = tracker.build(startMark)
            )
        } catch (e: Exception) {
            AgentResult.Error("Provider error: ${e.message}", tracker.build(startMark))
        }
    }

    // ─────────────────────────────────────────────────────────
    // Agentic loop — run()
    // ─────────────────────────────────────────────────────────

    private suspend fun runAgenticLoop(
        task: String,
        sessionId: String?,
        tracker: MetricsTracker,
        startMark: kotlin.time.TimeMark
    ): AgentResult {
        val history = loadHistory(task, sessionId)
        val systemPrompt = buildSystemPrompt()

        invokeHooks(HookEvent.SessionStart(sessionId, task))?.let { blocked ->
            return AgentResult.Error(blocked, tracker.build(startMark))
        }

        repeat(config.maxIterations) {
            tracker.iterationCount++
            val request = buildRequest(history, systemPrompt)

            invokeHooks(HookEvent.PreLlmCall(request))?.let { blocked ->
                return AgentResult.Error(blocked, tracker.build(startMark))
            }

            val response = try {
                withRetry(config.retryPolicy) { config.provider.chat(request) }
            } catch (e: Exception) {
                return AgentResult.Error("Provider error: ${e.message}", tracker.build(startMark))
            }

            @Suppress("DEPRECATION")
            config.onLlmResponse?.invoke(response)
            tracker.addTokens(response.usage)

            invokeHooks(HookEvent.PostLlmCall(request, response))?.let { blocked ->
                return AgentResult.Error(blocked, tracker.build(startMark))
            }

            val extracted = extractThinkingAndPlan(response.text ?: "")
            val cleanText = extracted.cleanText.ifBlank { null }
            val effectiveText = if (config.mode == AgentMode.JSON && !cleanText.isNullOrBlank()) {
                extractJson(cleanText)
            } else {
                cleanText
            }
            val toolCalls = response.toolCalls

            if (!effectiveText.isNullOrBlank() || toolCalls.isNotEmpty()) {
                history += Message.assistant(effectiveText ?: "", toolCalls)
            }

            if (toolCalls.isNotEmpty()) {
                val results = executeToolCalls(toolCalls)
                for ((call, result) in results) {
                    history += Message.tool(call.id, result.output)
                    config.memory.append(MemoryEntry.toolUse(call, result))
                    tracker.addToolCall(call.name)
                }
                saveSession(history, sessionId)
                return@repeat // continue looping
            }

            if (!effectiveText.isNullOrBlank()) {
                config.memory.append(MemoryEntry.assistantMessage(effectiveText))
                saveSession(history, sessionId)
                invokeHooks(HookEvent.SessionEnd(sessionId, task, effectiveText))
                return AgentResult.Success(effectiveText, history, tracker.build(startMark))
            }

            return AgentResult.Error("No response from provider", tracker.build(startMark))
        }

        invokeHooks(HookEvent.Stop("Max iterations reached"))
        return AgentResult.Error(
            MaxIterationsException("Max iterations (${config.maxIterations}) reached").message
                ?: "Max iterations reached",
            tracker.build(startMark)
        )
    }

    // ─────────────────────────────────────────────────────────
    // Agentic loop — stream()
    // ─────────────────────────────────────────────────────────

    private suspend fun FlowCollector<AgentEvent>.streamAgenticLoop(
        task: String,
        sessionId: String?,
        tracker: MetricsTracker,
        startMark: kotlin.time.TimeMark
    ) {
        val history = loadHistory(task, sessionId)
        val systemPrompt = buildSystemPrompt()

        invokeHooks(HookEvent.SessionStart(sessionId, task))?.let { blocked ->
            emit(AgentEvent.Error(blocked))
            return
        }

        var done = false
        repeat(config.maxIterations) { iteration ->
            if (done) return@repeat

            tracker.iterationCount++
            emit(AgentEvent.Iteration(iteration + 1, config.maxIterations))

            val request = buildRequest(history, systemPrompt)
            emit(AgentEvent.LlmRequest(request))

            invokeHooks(HookEvent.PreLlmCall(request))?.let { blocked ->
                emit(AgentEvent.Error(blocked))
                emit(AgentEvent.Done("", tracker.build(startMark)))
                done = true
                return@repeat
            }

            val response = try {
                withRetry(config.retryPolicy) { config.provider.chat(request) }
            } catch (e: Exception) {
                emit(AgentEvent.Error("Provider error: ${e.message}"))
                emit(AgentEvent.Done("", tracker.build(startMark)))
                done = true
                return@repeat
            }

            @Suppress("DEPRECATION")
            config.onLlmResponse?.invoke(response)
            tracker.addTokens(response.usage)

            invokeHooks(HookEvent.PostLlmCall(request, response))?.let { blocked ->
                emit(AgentEvent.Error(blocked))
                emit(AgentEvent.Done("", tracker.build(startMark)))
                done = true
                return@repeat
            }

            // Extract and emit thinking / planning blocks
            val extracted = extractThinkingAndPlan(response.text ?: "")
            extracted.thinkingBlocks.forEach { emit(AgentEvent.Thinking(it)) }
            extracted.planBlocks.forEach { emit(AgentEvent.Planning(it)) }

            val cleanText = extracted.cleanText.ifBlank { null }
            val toolCalls = response.toolCalls

            if (!cleanText.isNullOrBlank() || toolCalls.isNotEmpty()) {
                history += Message.assistant(cleanText ?: "", toolCalls)
            }

            if (toolCalls.isNotEmpty()) {
                // Execute tools sequentially so we can emit per-tool events
                for (call in toolCalls) {
                    val toolStart = TimeSource.Monotonic.markNow()
                    emit(AgentEvent.ToolExecuting(call.name, call.args))
                    emit(AgentEvent.ToolCall(call.name, call.args, call.id))

                    // Hook: PreToolUse
                    val adjustedCall = when (val hookAction = invokeHookAction(HookEvent.PreToolUse(call))) {
                        is HookAction.Block -> {
                            val blocked = ToolResult("Blocked by hook: ${hookAction.reason}", isError = true)
                            val dur = toolStart.elapsedNow().inWholeMilliseconds
                            emit(AgentEvent.ToolCompleted(call.name, blocked.output, dur, true))
                            emit(AgentEvent.ToolResult(blocked.output))
                            history += Message.tool(call.id, blocked.output)
                            continue
                        }
                        is HookAction.Modify -> call.copy(args = hookAction.args)
                        else -> call
                    }

                    // Safety check
                    val safety = config.safety.checkToolCall(adjustedCall.name, adjustedCall.args)
                    if (!safety.allowed) {
                        val blocked = ToolResult("Blocked: ${safety.reason}", isError = true)
                        val dur = toolStart.elapsedNow().inWholeMilliseconds
                        emit(AgentEvent.ToolCompleted(adjustedCall.name, blocked.output, dur, true))
                        emit(AgentEvent.ToolResult(blocked.output))
                        history += Message.tool(adjustedCall.id, blocked.output)
                        continue
                    }

                    val tool = config.tools.find { it.name == adjustedCall.name }
                    if (tool == null) {
                        emit(AgentEvent.Error("Unknown tool: ${adjustedCall.name}"))
                        emit(AgentEvent.Done("", tracker.build(startMark)))
                        done = true
                        return@repeat
                    }

                    // Approval check
                    if (tool.requiresApproval) {
                        emit(AgentEvent.ToolApprovalRequired(adjustedCall.name, adjustedCall.args, adjustedCall.id))
                        val approved = config.toolApprovalHandler?.invoke(adjustedCall.name, adjustedCall.args) ?: false
                        if (!approved) {
                            val blocked = ToolResult("Tool approval denied", isError = true)
                            val dur = toolStart.elapsedNow().inWholeMilliseconds
                            emit(AgentEvent.ToolCompleted(adjustedCall.name, blocked.output, dur, true))
                            emit(AgentEvent.ToolResult(blocked.output))
                            history += Message.tool(adjustedCall.id, blocked.output)
                            continue
                        }
                    }

                    @Suppress("DEPRECATION")
                    config.onToolCall?.invoke(adjustedCall.name, adjustedCall.args)

                    val execResult = try {
                        tool.execute(adjustedCall.args)
                    } catch (e: Exception) {
                        ToolResult("Error executing ${adjustedCall.name}: ${e.message}", isError = true)
                    }

                    invokeHooks(HookEvent.PostToolUse(adjustedCall, execResult))

                    val duration = toolStart.elapsedNow().inWholeMilliseconds
                    emit(AgentEvent.ToolCompleted(adjustedCall.name, execResult.output, duration, execResult.isError))
                    emit(AgentEvent.ToolResult(execResult.output))
                    history += Message.tool(adjustedCall.id, execResult.output)
                    config.memory.append(MemoryEntry.toolUse(adjustedCall, execResult))
                    tracker.addToolCall(adjustedCall.name)
                }

                saveSession(history, sessionId)
                // Fall through → next repeat iteration

            } else if (!cleanText.isNullOrBlank()) {
                // Final response — emit word by word for a streaming feel
                val words = cleanText.split(" ")
                words.forEachIndexed { i, word ->
                    if (word.isNotEmpty()) emit(AgentEvent.Token(if (i == 0) word else " $word"))
                }
                config.memory.append(MemoryEntry.assistantMessage(cleanText))
                saveSession(history, sessionId)
                invokeHooks(HookEvent.SessionEnd(sessionId, task, cleanText))
                emit(AgentEvent.Done(cleanText, tracker.build(startMark)))
                done = true

            } else {
                emit(AgentEvent.Error("No response from provider"))
                emit(AgentEvent.Done("", tracker.build(startMark)))
                done = true
            }
        }

        if (!done) {
            invokeHooks(HookEvent.Stop("Max iterations reached"))
            emit(AgentEvent.Error("Max iterations (${config.maxIterations}) reached"))
            emit(AgentEvent.Done("", tracker.build(startMark)))
        }
    }

    // ─────────────────────────────────────────────────────────
    // Prompt helpers
    // ─────────────────────────────────────────────────────────

    private fun buildSystemPrompt(): String = when (config.mode) {
        AgentMode.THINK -> config.systemPrompt.trimEnd() + "\n\n" + """
Before each response, reason through your thinking step by step inside <think>...</think> tags.
Format:
<think>
[Your internal reasoning]
</think>
[Your actual response or tool use]""".trimIndent()

        AgentMode.PLAN -> config.systemPrompt.trimEnd() + "\n\n" + """
When given a complex task, first create a detailed plan in <plan>...</plan> tags, then execute it.
Format:
<plan>
Step 1: [description]
Step 2: [description]
</plan>
[Execute the plan step by step]""".trimIndent()

        else -> config.systemPrompt
    }

    private fun buildJsonSystemPrompt(): String = config.systemPrompt.trimEnd() + buildString {
        append("\n\nIMPORTANT: Respond with valid JSON ONLY. No markdown code blocks, no explanations — pure JSON.")
        config.jsonSchema?.let { append("\n\nExpected JSON schema:\n$it") }
    }

    // ─────────────────────────────────────────────────────────
    // Text extraction helpers
    // ─────────────────────────────────────────────────────────

    private fun extractThinkingAndPlan(text: String): ThinkingExtraction {
        val thinkRegex = Regex("<think>(.*?)</think>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val planRegex = Regex("<plan>(.*?)</plan>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        val thinking = thinkRegex.findAll(text).map { it.groupValues[1].trim() }.toList()
        var remaining = thinkRegex.replace(text, "").trim()
        val plans = planRegex.findAll(remaining).map { it.groupValues[1].trim() }.toList()
        remaining = planRegex.replace(remaining, "").trim()

        return ThinkingExtraction(thinking, plans, remaining)
    }

    private fun extractJson(text: String): String {
        // 1. Try fenced code block
        Regex("```(?:json)?\\s*([\\s\\S]*?)```").find(text)?.let { return it.groupValues[1].trim() }
        // 2. Try raw JSON object
        Regex("\\{[\\s\\S]*\\}").find(text)?.let { return it.value }
        // 3. Try raw JSON array
        Regex("\\[[\\s\\S]*\\]").find(text)?.let { return it.value }
        return text.trim()
    }

    // ─────────────────────────────────────────────────────────
    // Request building
    // ─────────────────────────────────────────────────────────

    private suspend fun buildRequest(
        history: List<Message>,
        systemPrompt: String = config.systemPrompt
    ): ChatRequest {
        val fitted = config.contextManager.fitMessages(
            messages = history,
            maxTokens = config.maxTokensPerTurn,
            countTokens = { config.provider.countTokens(it) }
        )
        return ChatRequest(
            messages = fitted,
            tools = config.tools.map { it.toSchema() },
            systemPrompt = systemPrompt,
            maxTokens = config.maxTokensPerTurn
        )
    }

    // ─────────────────────────────────────────────────────────
    // Session helpers
    // ─────────────────────────────────────────────────────────

    private suspend fun loadHistory(task: String, sessionId: String?): MutableList<Message> {
        val history = if (sessionId == null) mutableListOf()
        else config.sessionStore.load(sessionId)?.history?.toMutableList() ?: mutableListOf()

        if (history.none { it is Message.User && it.content == task }) {
            history += Message.user(task)
            config.memory.append(MemoryEntry.userMessage(task))
        }
        return history
    }

    private suspend fun saveSession(history: List<Message>, sessionId: String?) {
        if (sessionId == null) return
        val existing = config.sessionStore.load(sessionId)
        config.sessionStore.save(
            AgentSession(
                id = sessionId,
                history = history,
                createdAtMillis = existing?.createdAtMillis ?: 0L,
                updatedAtMillis = 0L
            )
        )
    }

    // ─────────────────────────────────────────────────────────
    // Concurrent tool execution (used by run())
    // ─────────────────────────────────────────────────────────

    private suspend fun executeToolCalls(
        toolCalls: List<ToolCall>
    ): List<Pair<ToolCall, ToolResult>> = coroutineScope {
        toolCalls.map { call ->
            async {
                when (val prepared = prepareToolCall(call)) {
                    is PreparedToolCall.Blocked -> {
                        invokeHooks(HookEvent.PostToolUse(prepared.call, prepared.result))
                        prepared.call to prepared.result
                    }
                    is PreparedToolCall.Executable -> {
                        val result = try {
                            prepared.tool.execute(prepared.call.args)
                        } catch (error: Throwable) {
                            throw ToolExecutionException(
                                "Tool ${prepared.call.name} failed: ${error.message}", error
                            )
                        }
                        invokeHooks(HookEvent.PostToolUse(prepared.call, result))
                        prepared.call to result
                    }
                }
            }
        }.awaitAll()
    }

    private suspend fun prepareToolCall(toolCall: ToolCall): PreparedToolCall {
        var effectiveCall = toolCall

        when (val action = invokeHookAction(HookEvent.PreToolUse(toolCall))) {
            is HookAction.Block ->
                return PreparedToolCall.Blocked(toolCall, ToolResult("Blocked: ${action.reason}", isError = true))
            is HookAction.Modify -> effectiveCall = toolCall.copy(args = action.args)
            HookAction.Continue, null -> Unit
        }

        val safety = config.safety.checkToolCall(effectiveCall.name, effectiveCall.args)
        if (!safety.allowed) {
            return PreparedToolCall.Blocked(
                effectiveCall, ToolResult("Blocked: ${safety.reason}", isError = true)
            )
        }

        val tool = config.tools.find { it.name == effectiveCall.name }
            ?: throw ToolExecutionException("Unknown tool: ${effectiveCall.name}")

        if (tool.requiresApproval) {
            val approved = config.toolApprovalHandler?.invoke(effectiveCall.name, effectiveCall.args) ?: false
            if (!approved) {
                return PreparedToolCall.Blocked(
                    effectiveCall, ToolResult("Tool approval denied", isError = true)
                )
            }
        }

        @Suppress("DEPRECATION")
        config.onToolCall?.invoke(effectiveCall.name, effectiveCall.args)
        return PreparedToolCall.Executable(effectiveCall, tool)
    }

    // ─────────────────────────────────────────────────────────
    // Hook helpers
    // ─────────────────────────────────────────────────────────

    private suspend fun invokeHooks(event: HookEvent): String? =
        when (val action = invokeHookAction(event)) {
            is HookAction.Block -> action.reason
            else -> null
        }

    private suspend fun invokeHookAction(event: HookEvent): HookAction? {
        var finalAction: HookAction = HookAction.Continue
        for (hook in config.hooks) {
            when (val action = hook.onEvent(event)) {
                HookAction.Continue -> Unit
                is HookAction.Block -> return action
                is HookAction.Modify -> finalAction = action
            }
        }
        return finalAction
    }

    // ─────────────────────────────────────────────────────────
    // Private helpers / data classes
    // ─────────────────────────────────────────────────────────

    private fun AgentTool.toSchema() = ToolSchema(name = name, description = description, inputSchema = schema)

    private data class ThinkingExtraction(
        val thinkingBlocks: List<String>,
        val planBlocks: List<String>,
        val cleanText: String
    )

    /** Accumulates streaming tool-call deltas into a single complete ToolCall. */
    private data class ToolCallAccumulator(val id: String, val name: String, val args: JsonObject) {
        fun toToolCall() = ToolCall(id = id, name = name, args = args)
    }

    private sealed class PreparedToolCall {
        data class Executable(val call: ToolCall, val tool: AgentTool) : PreparedToolCall()
        data class Blocked(val call: ToolCall, val result: ToolResult) : PreparedToolCall()
    }

    private inner class MetricsTracker(val mode: String) {
        var iterationCount = 0
        var toolCallCount = 0
        var totalInputTokens = 0
        var totalOutputTokens = 0
        val toolsUsed = mutableListOf<String>()

        fun addTokens(usage: Usage?) {
            totalInputTokens += usage?.inputTokens ?: 0
            totalOutputTokens += usage?.outputTokens ?: 0
        }

        fun addToolCall(toolName: String) {
            toolCallCount++
            toolsUsed.add(toolName)
        }

        fun build(startMark: kotlin.time.TimeMark) = AgentMetrics(
            iterationCount = iterationCount,
            toolCallCount = toolCallCount,
            totalInputTokens = totalInputTokens,
            totalOutputTokens = totalOutputTokens,
            durationMs = startMark.elapsedNow().inWholeMilliseconds,
            toolsUsed = toolsUsed.toList(),
            mode = mode
        )
    }
}
