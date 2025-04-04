# KMMAgent

**KMMAgent** is a powerful, production-ready AI Agent library for Kotlin Multiplatform.
Build intelligent agents that reason, plan, use tools, search the web, and hold multi-turn conversations — on **Android**, **iOS**, **JVM**, and **Linux** from a single codebase.

---

## Features

- **Multiple execution modes** — ReAct, Think, Plan, Generate, JSON
- **Real-time streaming** — observe every token, tool call, and thought as it happens
- **Web search** — built-in Tavily and DuckDuckGo providers, no glue code needed
- **Multi-turn chat** — persistent `ChatSession` with automatic context management
- **Hooks / lifecycle** — intercept and control any stage of agent execution
- **Retry with backoff** — resilient to transient API failures out of the box
- **Concurrent tool execution** — parallel tool calls via Kotlin coroutines
- **Rich observability** — `AgentMetrics` (iterations, tokens, duration, tools used) on every result
- **Multiple LLM providers** — Claude (Anthropic), OpenAI, Azure, OpenRouter, any OpenAI-compatible endpoint
- **Tool approval** — require explicit confirmation before sensitive tools execute
- **Session persistence** — resume conversations across runs with stable session IDs
- **Kotlin Multiplatform** — one API, all platforms

---

## Supported Platforms

| Platform | Status |
|----------|--------|
| Android | ✅ |
| iOS (arm64, x64, Simulator) | ✅ |
| JVM | ✅ |
| Linux x64 | ✅ |

---

## Installation

Add to your `build.gradle.kts`:

```kotlin
dependencies {
    implementation("io.kmmagent:kmm-agent:1.0.0")
}
```

---

## Quick Start

### 1. Simple agent run

```kotlin
val agent = AgentRunner.builder()
    .provider(OpenRouterProvider(apiKey = "your-key", model = "gpt-4o"))
    .tools(CalculatorTool(), EchoTool())
    .build()

val result = agent.run("What is 15 * 4?")
when (result) {
    is AgentResult.Success -> println(result.output)
    is AgentResult.Error   -> println("Error: ${result.message}")
}
```

### 2. Single-shot text generation

```kotlin
val text = agent.generate("Write a tagline for a Kotlin library.")
```

### 3. Structured JSON output

```kotlin
val result = agent.json(
    prompt = "Extract name and age from: Alice is 30 years old.",
    schema = """{"type":"object","properties":{"name":{"type":"string"},"age":{"type":"integer"}}}"""
)
// result.output → {"name":"Alice","age":30}
```

### 4. Real-time streaming

```kotlin
agent.stream("Explain coroutines step by step.").collect { event ->
    when (event) {
        is AgentEvent.Token         -> print(event.text)
        is AgentEvent.Thinking      -> println("\n[thinking] ${event.content}")
        is AgentEvent.ToolExecuting -> println("\n[tool] ${event.toolName}")
        is AgentEvent.ToolCompleted -> println("[result] ${event.result}")
        is AgentEvent.Done          -> println("\nDone in ${event.metrics?.durationMs}ms")
        else -> {}
    }
}
```

### 5. Multi-turn chat

```kotlin
val chat = agent.startChat(systemPrompt = "You are a helpful coding assistant.")

val r1 = chat.send("My project uses Kotlin and Ktor.")
val r2 = chat.send("What framework did I mention?") // remembers context

println(chat.getHistory()) // full conversation history
chat.clear()               // reset the session
```

### 6. Web search

```kotlin
val agent = AgentRunner.builder()
    .provider(OpenRouterProvider(apiKey = "..."))
    .tools(
        WebSearchTool(TavilySearchProvider(apiKey = "tvly-...")), // best quality
        // or free:
        WebSearchTool(DuckDuckGoSearchProvider())
    )
    .build()

val result = agent.run("What are the latest Kotlin Multiplatform features?")
```

### 7. Think & Plan modes

```kotlin
// THINK — model reasons step by step before answering
val thinkAgent = AgentRunner.builder()
    .provider(provider)
    .mode(AgentMode.THINK)
    .build()

// PLAN — model creates a plan first, then executes
val planAgent = AgentRunner.builder()
    .provider(provider)
    .mode(AgentMode.PLAN)
    .tools(WebSearchTool(DuckDuckGoSearchProvider()), CalculatorTool())
    .build()
```

---

## Providers

| Provider | Class | Notes |
|----------|-------|-------|
| Anthropic Claude | `ClaudeProvider` | Requires `ANTHROPIC_API_KEY` |
| OpenAI | `OpenAiProvider` | Supports GPT-4o, o1, etc. |
| Azure OpenAI | `OpenAiProvider(endpoint = AzureEndpoint(...))` | Enterprise Azure deployments |
| OpenRouter | `OpenRouterProvider` | 100+ models via one API |
| OpenAI-compatible | `OpenAiProvider(endpoint = CustomEndpoint(...))` | Ollama, LM Studio, etc. |

---

## Hooks

Hooks let you observe and control every stage of agent execution:

```kotlin
val hook = AgentHook { event ->
    when (event) {
        is HookEvent.PreToolUse -> {
            println("About to call: ${event.toolCall.name}")
            if (event.toolCall.name == "dangerous_tool")
                HookAction.Block("Not allowed")
            else
                HookAction.Continue
        }
        is HookEvent.PostToolUse -> {
            println("Tool result: ${event.result.output}")
            HookAction.Continue
        }
        else -> HookAction.Continue
    }
}

val agent = AgentRunner.builder()
    .provider(provider)
    .hooks(hook)
    .build()
```

---

## AgentMetrics

Every result carries runtime metrics:

```kotlin
val result = agent.run("...")
if (result is AgentResult.Success) {
    val m = result.metrics
    println("Iterations : ${m.iterationCount}")
    println("Tools used : ${m.toolsUsed}")
    println("Tokens in  : ${m.totalInputTokens}")
    println("Tokens out : ${m.totalOutputTokens}")
    println("Duration   : ${m.durationMs}ms")
    println("Mode       : ${m.mode}")
}
```

---

## Tool Approval

Mark sensitive tools as requiring explicit approval before execution:

```kotlin
class DeleteFileTool : AgentTool {
    override val requiresApproval = true
    // ...
}

val agent = AgentRunner.builder()
    .provider(provider)
    .tools(DeleteFileTool())
    .toolApprovalHandler { toolName, args ->
        // return true to allow, false to block
        showConfirmationDialog(toolName, args)
    }
    .build()
```

---

## Custom Tools

Implement `AgentTool` to give the agent any capability:

```kotlin
class WeatherTool : AgentTool {
    override val name = "get_weather"
    override val description = "Get the current weather for a city."
    override val schema = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("city") {
                put("type", "string")
                put("description", "City name")
            }
        }
        putJsonArray("required") { add("city") }
    }

    override suspend fun execute(input: JsonObject): ToolResult {
        val city = input["city"]?.jsonPrimitive?.content
            ?: return ToolResult("Missing city", isError = true)
        // call your weather API here
        return ToolResult("Weather in $city: Sunny, 24°C")
    }
}
```

---

## Architecture

```
AgentRunner
  └── Orchestrator
        ├── LlmProvider     (Claude / OpenAI / OpenRouter / ...)
        ├── AgentTool[]     (Calculator / WebSearch / Custom / ...)
        ├── ContextManager  (SlidingWindow / Summarizing)
        ├── SessionStore    (InMemory / Custom)
        ├── RetryExecutor   (exponential backoff)
        ├── SafetyGuard     (content filtering)
        └── AgentHook[]     (lifecycle callbacks)
```

**Execution modes:**

| Mode | Description |
|------|-------------|
| `REACT` | Default — ReAct loop: reason → act → observe → repeat |
| `THINK` | Extended thinking via `<think>` blocks before acting |
| `PLAN` | Creates a `<plan>` first, then executes step by step |
| `GENERATE` | Single LLM call, no tools, plain text output |
| `JSON` | Single LLM call, structured JSON output |

---

## License

MIT — see [LICENSE](LICENSE) for details.
