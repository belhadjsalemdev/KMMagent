package io.kmmagent.tools

import io.kmmagent.api.AgentTool
import io.kmmagent.models.ToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class MockTool(
    override val name: String,
    override val description: String,
    private val executeFn: (JsonObject) -> ToolResult
) : AgentTool {

    override val schema: JsonObject = buildJsonObject {
        put("type", "object")
        put("properties", buildJsonObject {
            put("input", buildJsonObject {
                put("type", "string")
                put("description", "Input for mock tool")
            })
        })
    }

    override suspend fun execute(input: JsonObject): ToolResult {
        return executeFn(input)
    }
}

class AlwaysFailTool : AgentTool {
    override val name: String = "fail"
    override val description: String = "Always fails"
    
    override val schema: JsonObject = buildJsonObject {
        put("type", "object")
    }

    override suspend fun execute(input: JsonObject): ToolResult {
        return ToolResult(output = "This tool always fails", isError = true)
    }
}