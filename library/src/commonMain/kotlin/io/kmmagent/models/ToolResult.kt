package io.kmmagent.models

data class ToolResult(
    val output: String,
    val isError: Boolean = false,
    val metadata: Map<String, Any> = emptyMap()
)