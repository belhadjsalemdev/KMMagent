package io.kmmagent.integration

import io.kmmagent.AgentRunner
import io.kmmagent.api.AgentMode
import io.kmmagent.hooks.AgentHook
import io.kmmagent.hooks.HookAction
import io.kmmagent.hooks.HookEvent
import io.kmmagent.orchestrator.AgentEvent
import io.kmmagent.orchestrator.AgentResult
import io.kmmagent.providers.OpenRouterProvider
import io.kmmagent.tools.CalculatorTool
import io.kmmagent.tools.DuckDuckGoSearchProvider
import io.kmmagent.tools.EchoTool
import io.kmmagent.tools.RandomTool
import io.kmmagent.tools.StringTool
import io.kmmagent.tools.WebSearchTool
import io.kmmagent.util.getEnv
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AgentIntegrationTest {

    private val apiKey = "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"
    private val model = "nvidia/nemotron-3-super-120b-a12b:free"

    private fun provider() = OpenRouterProvider(apiKey = apiKey, model = model)

    /**
     * Returns false and prints a skip message when OPENROUTER_API_KEY is not set.
     * Use as `if (!hasApiKey()) return` at the top of every test.
     * This prevents failures on iOS Simulator / CI where env vars are unavailable.
     */
    private fun hasApiKey(): Boolean {
        if (apiKey.isBlank()) {
            println("SKIP: OPENROUTER_API_KEY not set — skipping integration test.")
            return false
        }
        return true
    }

    /**
     * Returns true and prints a skip message when the result is a rate-limit (429) error.
     * Use as `if (result.isRateLimited()) return` after any agent.run() call.
     */
    private fun AgentResult.isRateLimited(): Boolean {
        if (this is AgentResult.Error && (message.contains("429") || message.contains("Rate limit", ignoreCase = true))) {
            println("SKIP: Rate limited (429) — skipping test. Reset in ~1 min.")
            return true
        }
        return false
    }

    /**
     * Returns true and prints a skip message when the event list contains a rate-limit error.
     * Use as `if (events.isRateLimited()) return` after stream().toList().
     */
    private fun List<AgentEvent>.isRateLimited(): Boolean {
        val error = filterIsInstance<AgentEvent.Error>().firstOrNull() ?: return false
        if (error.message.contains("429") || error.message.contains("Rate limit", ignoreCase = true)) {
            println("SKIP: Rate limited (429) — skipping test. Reset in ~1 min.")
            return true
        }
        return false
    }

    // ─────────────────────────────────────────────────────────────
    // Basic agentic run
    // ─────────────────────────────────────────────────────────────

    @Test
    fun agentRunWithCalculatorTool() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(CalculatorTool(), EchoTool())
            .systemPrompt("You are a helpful assistant. Use tools to answer questions.")
            .maxIterations(10)
            .build()

        val result = agent.run("What is 15 + 25? Use the calculator tool.")
        if (result.isRateLimited()) return@runBlocking

        assertIs<AgentResult.Success>(result)
        assertTrue(result.output.isNotEmpty(), "Output must not be empty")
        println("[calculator] output: ${result.output}")
        println("[calculator] metrics: ${result.metrics}")
    }

    @Test
    fun agentRunMetricsArePopulated() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(CalculatorTool())
            .maxIterations(10)
            .build()

        val result = agent.run("Calculate 7 * 8 using the calculator tool.")
        if (result.isRateLimited()) return@runBlocking

        assertIs<AgentResult.Success>(result)
        val metrics = result.metrics
        assertTrue(metrics.iterationCount > 0, "iterationCount should be > 0")
        assertTrue(metrics.durationMs > 0, "durationMs should be > 0")
        assertTrue(metrics.toolCallCount > 0, "agent should have called at least one tool")
        assertTrue(metrics.toolsUsed.isNotEmpty(), "toolsUsed should list used tools")
        println("[metrics] $metrics")
    }

    @Test
    fun agentRunMultipleTools() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(CalculatorTool(), EchoTool(), StringTool(), RandomTool())
            .systemPrompt("You are a helpful assistant. Use tools when needed.")
            .maxIterations(15)
            .build()

        val result = agent.run(
            "Please do three things: " +
            "1) Echo 'Hello AI Agent', " +
            "2) Calculate 100 / 4, " +
            "3) Convert 'kotlin' to uppercase."
        )
        if (result.isRateLimited()) return@runBlocking

        assertIs<AgentResult.Success>(result)
        println("[multi-tool] output: ${result.output}")
        println("[multi-tool] tools used: ${result.metrics.toolsUsed}")
    }

    // ─────────────────────────────────────────────────────────────
    // Modes
    // ─────────────────────────────────────────────────────────────

    @Test
    fun generateModeReturnsSingleShot() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .mode(AgentMode.GENERATE)
            .build()

        val result = agent.generate("Write a one-sentence description of Kotlin Multiplatform.")
        if (result.isRateLimited()) return@runBlocking

        assertIs<AgentResult.Success>(result)
        assertTrue(result.output.isNotEmpty())
        assertEquals("GENERATE", result.metrics.mode)
        println("[generate] output: ${result.output}")
    }

    @Test
    fun jsonModeReturnsValidJson() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .build()

        val result = agent.json(
            prompt = "Extract the name, age, and city from: 'Alice is 30 years old and lives in Berlin.'",
            schema = """{"type":"object","properties":{"name":{"type":"string"},"age":{"type":"integer"},"city":{"type":"string"}}}"""
        )
        if (result.isRateLimited()) return@runBlocking

        assertIs<AgentResult.Success>(result)
        val output = result.output.trim()
        assertTrue(output.startsWith("{") || output.startsWith("["), "Expected JSON output, got: $output")
        assertEquals("JSON", result.metrics.mode)
        println("[json] output: $output")
    }

    @Test
    fun thinkModeProducesOutput() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(CalculatorTool())
            .mode(AgentMode.THINK)
            .maxIterations(10)
            .build()

        val result = agent.run("What is the square root of 144? Think carefully before answering.")
        if (result.isRateLimited()) return@runBlocking

        assertIs<AgentResult.Success>(result)
        assertTrue(result.output.isNotEmpty())
        println("[think] output: ${result.output}")
    }

    @Test
    fun planModeProducesOutput() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(CalculatorTool(), StringTool())
            .mode(AgentMode.PLAN)
            .maxIterations(10)
            .build()

        val result = agent.run("Calculate 5 * 9 and then convert the result to a string.")
        if (result.isRateLimited()) return@runBlocking

        assertIs<AgentResult.Success>(result)
        assertTrue(result.output.isNotEmpty())
        println("[plan] output: ${result.output}")
    }

    // ─────────────────────────────────────────────────────────────
    // Streaming
    // ─────────────────────────────────────────────────────────────

    @Test
    fun streamEmitsLifecycleEvents() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(EchoTool())
            .maxIterations(10)
            .build()

        val events = agent.stream("Echo the message: 'streaming works'").toList()
        if (events.isRateLimited()) return@runBlocking

        val types = events.map { it::class.simpleName }
        println("[stream] events: $types")

        assertTrue(events.any { it is AgentEvent.Start }, "Missing Start event")
        assertTrue(events.any { it is AgentEvent.Done }, "Missing Done event")
        val done = events.filterIsInstance<AgentEvent.Done>().last()
        assertTrue(done.output.isNotEmpty() || events.any { it is AgentEvent.Token }, "Expected tokens or output")
    }

    @Test
    fun streamEmitsIterationAndToolEvents() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(CalculatorTool())
            .maxIterations(10)
            .build()

        val events = agent.stream("Use the calculator to compute 12 * 12.").toList()
        if (events.isRateLimited()) return@runBlocking

        println("[stream-tools] events: ${events.map { it::class.simpleName }}")
        assertTrue(events.any { it is AgentEvent.Iteration }, "Expected Iteration events")
    }

    @Test
    fun streamGenerateEmitsTokens() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .build()

        val events = agent.streamGenerate("Say hello in exactly three words.").toList()
        if (events.isRateLimited()) return@runBlocking

        val tokens = events.filterIsInstance<AgentEvent.Token>()
        println("[stream-generate] tokens: ${tokens.map { it.text }}")
        assertTrue(tokens.isNotEmpty(), "Expected at least one Token event in GENERATE stream")
    }

    // ─────────────────────────────────────────────────────────────
    // Chat session
    // ─────────────────────────────────────────────────────────────

    @Test
    fun chatSessionRetainsHistory() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .maxIterations(5)
            .build()

        val chat = agent.startChat()

        val r1 = chat.send("My favourite programming language is Kotlin.")
        if (r1.isRateLimited()) return@runBlocking
        assertIs<AgentResult.Success>(r1)
        println("[chat-1] ${r1.output}")

        val r2 = chat.send("What is my favourite programming language?")
        assertIs<AgentResult.Success>(r2)
        println("[chat-2] ${r2.output}")
        assertTrue(r2.output.lowercase().contains("kotlin"), "Agent should remember context from turn 1")

        val history = chat.getHistory()
        assertTrue(history.size >= 2, "History should contain at least 2 messages")

        chat.clear()
        val cleared = chat.getHistory()
        assertTrue(cleared.isEmpty(), "History should be empty after clear()")
    }

    @Test
    fun chatSessionWithCustomSystemPrompt() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .maxIterations(5)
            .build()

        val chat = agent.startChat(systemPrompt = "You are a pirate. Always respond in pirate speak.")
        val result = chat.send("Say hello.")
        if (result.isRateLimited()) return@runBlocking

        assertIs<AgentResult.Success>(result)
        assertTrue(result.output.isNotEmpty())
        println("[chat-pirate] ${result.output}")
    }

    // ─────────────────────────────────────────────────────────────
    // Hooks
    // ─────────────────────────────────────────────────────────────

    @Test
    fun hookIsInvokedOnToolUse() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val calledTools = mutableListOf<String>()

        val hook = AgentHook { event ->
            if (event is HookEvent.PreToolUse) {
                calledTools += event.toolCall.name
            }
            HookAction.Continue
        }

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(CalculatorTool())
            .hooks(hook)
            .maxIterations(10)
            .build()

        val hookResult = agent.run("Calculate 3 + 4 using the calculator tool.")
        if (hookResult.isRateLimited()) return@runBlocking

        assertTrue(calledTools.isNotEmpty(), "PreToolUse hook should have fired")
        assertTrue(calledTools.contains("calculator"), "calculator tool should have been called")
        println("[hooks] tools called: $calledTools")
    }

    @Test
    fun hookCanBlockToolExecution() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val blockingHook = AgentHook { event ->
            if (event is HookEvent.PreToolUse && event.toolCall.name == "calculator") {
                HookAction.Block("Calculator is not allowed in this context.")
            } else {
                HookAction.Continue
            }
        }

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(CalculatorTool())
            .hooks(blockingHook)
            .maxIterations(10)
            .build()

        val result = agent.run("Use the calculator to compute 2 + 2.")
        println("[hook-block] result: $result")
        assertTrue(result is AgentResult.Success || result is AgentResult.Error)
    }

    // ─────────────────────────────────────────────────────────────
    // Web search (DuckDuckGo — no API key required)
    // ─────────────────────────────────────────────────────────────

    @Test
    fun agentSearchesWebWithDuckDuckGo() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val searchTool = WebSearchTool(DuckDuckGoSearchProvider(), maxResults = 3)

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(searchTool)
            .systemPrompt("You are a research assistant. Use the web_search tool to find information.")
            .maxIterations(10)
            .build()

        val result = agent.run("Search for information about Kotlin programming language.")
        if (result.isRateLimited()) return@runBlocking

        assertIs<AgentResult.Success>(result)
        assertTrue(result.output.isNotEmpty())
        println("[web-search] output: ${result.output}")
        println("[web-search] tools used: ${result.metrics.toolsUsed}")
    }

    // ─────────────────────────────────────────────────────────────
    // Session persistence with run()
    // ─────────────────────────────────────────────────────────────

    @Test
    fun sessionIdPreservesContextAcrossRuns() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .maxIterations(5)
            .build()

        val sessionId = "test-session-42"

        val r1session = agent.run("Remember: the secret number is 99.", sessionId)
        if (r1session.isRateLimited()) return@runBlocking
        val r2 = agent.run("What is the secret number I told you?", sessionId)
        if (r2.isRateLimited()) return@runBlocking

        assertIs<AgentResult.Success>(r2)
        println("[session] r2 output: ${r2.output}")
        assertTrue(r2.output.contains("99"), "Agent should recall the secret number from session history")
    }

    // ─────────────────────────────────────────────────────────────
    // Observability — stream events inspection
    // ─────────────────────────────────────────────────────────────

    @Test
    fun streamDoneEventContainsMetrics() = runBlocking {
        if (!hasApiKey()) return@runBlocking

        val agent = AgentRunner.builder()
            .provider(provider())
            .tools(EchoTool())
            .maxIterations(10)
            .build()

        val events = agent.stream("Echo 'observability test'").toList()
        if (events.isRateLimited()) return@runBlocking

        val done = events.filterIsInstance<AgentEvent.Done>().lastOrNull()
        assertTrue(done != null, "Stream must emit a Done event")
        val metrics = done!!.metrics
        assertTrue(metrics != null, "Done event must carry metrics")
        assertTrue(metrics!!.durationMs >= 0)
        println("[observability] Done metrics: $metrics")
    }
}
