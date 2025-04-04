package io.kmmagent.providers

import io.kmmagent.api.LlmProvider
import io.kmmagent.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class GeminiProvider(
    private val apiKey: String,
    private val model: String = "gemini-1.5-pro"
) : LlmProvider {

    override val name: String = "Gemini ($model) - configure HttpClient manually"

    override suspend fun chat(request: ChatRequest): ChatResponse {
        return ChatResponse(text = "Configure custom HttpClient to use Gemini", stopReason = "stop", usage = null)
    }

    override fun stream(request: ChatRequest): Flow<ChatChunk> = flow {
        emit(ChatChunk.Done)
    }

    override suspend fun countTokens(messages: List<Message>): Int {
        return messages.sumOf { it.content.length / 4 }
    }
}