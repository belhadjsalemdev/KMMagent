package io.kmmagent.tools

import io.kmmagent.models.SearchResult
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.serialization.json.*

/**
 * Web search powered by [Tavily](https://tavily.com/).
 * Tavily is purpose-built for AI agents — returns clean, relevant snippets.
 *
 * Requires a Tavily API key (free tier available at tavily.com).
 *
 * @param apiKey  Your Tavily API key.
 * @param searchDepth  `"basic"` (faster, default) or `"advanced"` (more thorough).
 * @param includeAnswer  Whether to include Tavily's synthesized answer in the first result.
 */
class TavilySearchProvider(
    private val apiKey: String,
    private val searchDepth: String = "basic",
    private val includeAnswer: Boolean = false,
    private val client: HttpClient = HttpClient()
) : WebSearchProvider {

    override val name: String = "tavily"

    override suspend fun search(query: String, maxResults: Int): List<SearchResult> {
        val body = buildJsonObject {
            put("api_key", apiKey)
            put("query", query)
            put("search_depth", searchDepth)
            put("include_answer", includeAnswer)
            put("max_results", maxResults)
        }

        val response: HttpResponse = client.post("https://api.tavily.com/search") {
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }

        val responseText = response.bodyAsText()
        val json = Json.parseToJsonElement(responseText).jsonObject

        val results = mutableListOf<SearchResult>()

        // Tavily's synthesized answer (if requested) as first result
        if (includeAnswer) {
            json["answer"]?.jsonPrimitive?.contentOrNull?.let { answer ->
                if (answer.isNotBlank()) {
                    results += SearchResult(
                        title = "Tavily Answer",
                        url = "",
                        snippet = answer,
                        source = name
                    )
                }
            }
        }

        json["results"]?.jsonArray?.forEach { element ->
            val obj = element.jsonObject
            results += SearchResult(
                title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "",
                url = obj["url"]?.jsonPrimitive?.contentOrNull ?: "",
                snippet = obj["content"]?.jsonPrimitive?.contentOrNull ?: "",
                source = name
            )
        }

        return results.take(maxResults)
    }
}
