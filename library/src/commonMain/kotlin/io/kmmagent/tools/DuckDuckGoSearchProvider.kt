package io.kmmagent.tools

import io.kmmagent.models.SearchResult
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.serialization.json.*

/**
 * Free web search using the DuckDuckGo Instant Answer API.
 *
 * No API key required. Results come from DuckDuckGo's knowledge graph
 * (Abstract, RelatedTopics). Best for quick lookups; for deep web search
 * prefer [TavilySearchProvider].
 */
class DuckDuckGoSearchProvider(
    private val client: HttpClient = HttpClient()
) : WebSearchProvider {

    override val name: String = "duckduckgo"

    override suspend fun search(query: String, maxResults: Int): List<SearchResult> {
        val response: HttpResponse = client.get("https://api.duckduckgo.com/") {
            parameter("q", query)
            parameter("format", "json")
            parameter("no_html", "1")
            parameter("skip_disambig", "1")
            header(HttpHeaders.UserAgent, "KMMAgent/1.0")
        }

        val responseText = response.bodyAsText()
        val json = Json { ignoreUnknownKeys = true }.parseToJsonElement(responseText).jsonObject

        val results = mutableListOf<SearchResult>()

        // Instant Answer / Abstract
        val abstract_ = json["Abstract"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val abstractUrl = json["AbstractURL"]?.jsonPrimitive?.contentOrNull ?: ""
        val abstractSource = json["AbstractSource"]?.jsonPrimitive?.contentOrNull ?: "DuckDuckGo"
        if (abstract_ != null) {
            results += SearchResult(
                title = abstractSource,
                url = abstractUrl,
                snippet = abstract_,
                source = name
            )
        }

        // Related topics
        json["RelatedTopics"]?.jsonArray?.forEach { element ->
            if (results.size >= maxResults) return@forEach
            val obj = element.jsonObject
            val text = obj["Text"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val firstUrl = obj["FirstURL"]?.jsonPrimitive?.contentOrNull ?: ""
            results += SearchResult(
                title = text.take(80),
                url = firstUrl,
                snippet = text,
                source = name
            )
        }

        // If nothing found, return a "no results" placeholder so the agent knows
        if (results.isEmpty()) {
            results += SearchResult(
                title = "No results found",
                url = "",
                snippet = "DuckDuckGo returned no instant answers for: $query",
                source = name
            )
        }

        return results.take(maxResults)
    }
}
