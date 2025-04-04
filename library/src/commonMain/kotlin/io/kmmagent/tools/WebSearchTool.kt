package io.kmmagent.tools

import io.kmmagent.api.AgentTool
import io.kmmagent.models.ToolResult
import kotlinx.serialization.json.*

/**
 * An [AgentTool] that lets the agent search the web using any [WebSearchProvider].
 *
 * Usage:
 * ```kotlin
 * val searchTool = WebSearchTool(TavilySearchProvider(apiKey = "tvly-..."))
 * // or free, no key:
 * val searchTool = WebSearchTool(DuckDuckGoSearchProvider())
 * ```
 */
class WebSearchTool(
    private val provider: WebSearchProvider,
    private val maxResults: Int = 5
) : AgentTool {

    override val name: String = "web_search"

    override val description: String =
        "Search the web for up-to-date information. Use this when you need current facts, " +
        "news, documentation, or any information that may not be in your training data. " +
        "Returns titles, URLs, and relevant snippets from the top results."

    override val schema: JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("query") {
                put("type", "string")
                put("description", "The search query. Be specific and concise for best results.")
            }
            putJsonObject("max_results") {
                put("type", "integer")
                put("description", "Maximum number of results to return (1-10). Defaults to $maxResults.")
                put("default", maxResults)
            }
        }
        putJsonArray("required") { add("query") }
    }

    override suspend fun execute(input: JsonObject): ToolResult {
        val query = input["query"]?.jsonPrimitive?.contentOrNull
            ?: return ToolResult("Error: 'query' parameter is required.", isError = true)

        val count = input["max_results"]?.jsonPrimitive?.intOrNull ?: maxResults

        val results = try {
            provider.search(query, count.coerceIn(1, 10))
        } catch (e: Exception) {
            return ToolResult("Search failed: ${e.message}", isError = true)
        }

        if (results.isEmpty()) {
            return ToolResult("No results found for: $query")
        }

        val formatted = buildString {
            appendLine("Search results for: \"$query\"")
            appendLine("Provider: ${provider.name}")
            appendLine()
            results.forEachIndexed { index, result ->
                appendLine("[${index + 1}] ${result.title}")
                if (result.url.isNotBlank()) appendLine("    URL: ${result.url}")
                appendLine("    ${result.snippet}")
                appendLine()
            }
        }.trim()

        return ToolResult(formatted)
    }
}
