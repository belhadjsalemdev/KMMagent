package io.kmmagent.api

import io.kmmagent.models.ChatRequest
import io.kmmagent.models.ChatResponse
import io.kmmagent.models.ChatChunk
import io.kmmagent.models.Message
import kotlinx.coroutines.flow.Flow

interface LlmProvider {
    val name: String
    suspend fun chat(request: ChatRequest): ChatResponse
    fun stream(request: ChatRequest): Flow<ChatChunk>
    suspend fun countTokens(messages: List<Message>): Int
}