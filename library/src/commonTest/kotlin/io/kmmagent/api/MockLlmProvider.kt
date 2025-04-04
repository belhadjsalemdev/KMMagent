package io.kmmagent.api

import io.kmmagent.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonObject

class MockLlmProvider(
    private val responses: MutableList<ChatResponse> = mutableListOf(),
    private val streamResponses: MutableList<String> = mutableListOf()
) : LlmProvider {
    
    var callCount = 0
    private var streamCallCount = 0
    
    fun addResponse(response: ChatResponse) {
        responses.add(response)
    }
    
    fun addStreamResponse(text: String) {
        streamResponses.add(text)
    }
    
    fun clearResponses() {
        responses.clear()
        streamResponses.clear()
        callCount = 0
        streamCallCount = 0
    }

    override val name: String = "Mock"

    override suspend fun chat(request: ChatRequest): ChatResponse {
        return responses.getOrElse(callCount++) {
            ChatResponse(text = "Mock response", stopReason = "stop")
        }
    }

    override fun stream(request: ChatRequest): Flow<ChatChunk> = flow {
        val text = streamResponses.getOrElse(streamCallCount++) { "Mock stream response" }
        text.forEach { char ->
            emit(ChatChunk.TextDelta(char.toString()))
        }
        emit(ChatChunk.Done)
    }

    override suspend fun countTokens(messages: List<Message>): Int {
        return messages.sumOf { it.content.length / 4 }
    }
}