package io.kmmagent.api

import io.kmmagent.models.ToolResult
import kotlinx.serialization.json.JsonObject

interface AgentTool {
    val name: String
    val description: String
    val schema: JsonObject
    val requiresApproval: Boolean
        get() = false
    suspend fun execute(input: JsonObject): ToolResult
}
