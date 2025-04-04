package io.kmmagent.tools

import io.kmmagent.models.SearchResult

/**
 * Abstraction over different web search backends.
 * Implement this interface to plug in any search provider (Tavily, DuckDuckGo, Brave, etc.).
 */
interface WebSearchProvider {
    /**
     * The name of this provider (e.g. "tavily", "duckduckgo").
     * Used to tag [SearchResult.source].
     */
    val name: String

    /**
     * Search the web and return up to [maxResults] results.
     */
    suspend fun search(query: String, maxResults: Int = 5): List<SearchResult>
}
