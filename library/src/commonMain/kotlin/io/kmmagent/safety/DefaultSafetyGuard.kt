package io.kmmagent.safety

import io.kmmagent.api.SafetyGuard
import io.kmmagent.models.SafetyResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

class DefaultSafetyGuard(
    private val blockedCommands: List<String> = emptyList(),
    private val blockedPatterns: List<String> = emptyList()
) : SafetyGuard {

    override suspend fun checkInput(input: String): SafetyResult {
        return checkPattern(input)
    }

    override suspend fun checkToolCall(tool: String, args: JsonObject): SafetyResult {
        if (tool == "shell" || tool == "ShellTool") {
            val command = args["command"]?.jsonPrimitive?.content ?: ""
            val isBlocked = blockedCommands.any { command.startsWith(it) }
            if (isBlocked) {
                return SafetyResult(allowed = false, reason = "Command blocked: $command")
            }
        }
        return SafetyResult(allowed = true)
    }

    override suspend fun checkOutput(output: String): SafetyResult {
        return checkPattern(output)
    }

    private fun checkPattern(text: String): SafetyResult {
        val isBlocked = blockedPatterns.any { text.contains(it) }
        return if (isBlocked) {
            SafetyResult(allowed = false, reason = "Content blocked by pattern")
        } else {
            SafetyResult(allowed = true)
        }
    }
}