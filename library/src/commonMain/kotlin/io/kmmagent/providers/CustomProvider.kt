package io.kmmagent.providers

import io.kmmagent.api.LlmProvider
import io.kmmagent.models.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class CustomProvider(
    private val providerName: String,
    private val endpoint: String
) : LlmProvider {

    override val name: String = providerName

    override suspend fun chat(request: ChatRequest): ChatResponse {
        return ChatResponse(text = "Configure custom HttpClient to use $endpoint", stopReason = "stop", usage = null)
    }

    override fun stream(request: ChatRequest): Flow<ChatChunk> = flow {
        emit(ChatChunk.Done)
    }

    override suspend fun countTokens(messages: List<Message>): Int {
        return messages.sumOf { it.content.length / 4 }
    }

    class Builder {
        private var name: String = "Custom"
        private var endpoint: String = ""

        fun name(name: String) = apply { this.name = name }
        fun endpoint(endpoint: String) = apply { this.endpoint = endpoint }

        fun build(): CustomProvider {
            require(endpoint.isNotBlank()) { "Endpoint is required" }
            return CustomProvider(providerName = name, endpoint = endpoint)
        }
    }

    companion object {
        fun builder() = Builder()
    }
}