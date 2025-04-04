package io.kmmagent.api

import io.kmmagent.models.SafetyResult
import kotlinx.serialization.json.JsonObject

interface SafetyGuard {
    suspend fun checkInput(input: String): SafetyResult
    suspend fun checkToolCall(tool: String, args: JsonObject): SafetyResult
    suspend fun checkOutput(output: String): SafetyResult
}