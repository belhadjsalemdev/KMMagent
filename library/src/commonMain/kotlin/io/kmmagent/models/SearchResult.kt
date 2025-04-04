package io.kmmagent.models

/**
 * A single result returned by [io.kmmagent.tools.WebSearchProvider].
 */
data class SearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    /** Which search provider returned this result (e.g. "tavily", "duckduckgo"). */
    val source: String = ""
)
