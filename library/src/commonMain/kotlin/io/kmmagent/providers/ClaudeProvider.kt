package io.kmmagent.providers

import io.kmmagent.api.LlmProvider
import io.kmmagent.exceptions.ApiException
import io.kmmagent.models.ChatChunk
import io.kmmagent.models.ChatRequest
import io.kmmagent.models.ChatResponse
import io.kmmagent.models.Message
import io.kmmagent.models.ToolCall
import io.kmmagent.models.Usage
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ClaudeProvider(
    private val apiKey: String,
    private val model: String = "claude-sonnet-4-20250514",
    private val baseUrl: String = "https://api.anthropic.com/v1/messages",
    private val httpClient: HttpClient? = null
) : LlmProvider {

    private val client: HttpClient = httpClient ?: HttpClient {
        install(HttpTimeout) {
            requestTimeoutMillis = 120_000
            connectTimeoutMillis = 30_000
            socketTimeoutMillis = 120_000
        }
        expectSuccess = false
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    override val name: String = "Claude ($model)"

    override suspend fun chat(request: ChatRequest): ChatResponse {
        val response = client.post(baseUrl) {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            applyHeaders()
            setBody(buildBody(request, stream = false).toString())
        }

        val responseText = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw ApiException(response.status.value, responseText.ifBlank { "Claude API request failed" })
        }

        return parseChatResponse(json.parseToJsonElement(responseText).jsonObject)
    }

    override fun stream(request: ChatRequest): Flow<ChatChunk> = flow {
        val statement = client.preparePost(baseUrl) {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            applyHeaders()
            setBody(buildBody(request, stream = true).toString())
        }

        statement.execute { response ->
            if (!response.status.isSuccess()) {
                throw ApiException(response.status.value, response.bodyAsText())
            }

            val channel = response.bodyAsChannel()
            while (!channel.isClosedForRead) {
                val line = channel.readUTF8Line(Int.MAX_VALUE) ?: break
                if (!line.startsWith("data: ")) continue

                val payload = line.removePrefix("data: ").trim()
                if (payload.isEmpty()) continue
                val chunk = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: continue

                when (chunk["type"]?.jsonPrimitive?.stringContentOrNull()) {
                    "content_block_start" -> {
                        val contentBlock = chunk["content_block"]?.jsonObject ?: continue
                        if (contentBlock["type"]?.jsonPrimitive?.stringContentOrNull() == "tool_use") {
                            emit(
                                ChatChunk.ToolCallDelta(
                                    toolName = contentBlock["name"]?.jsonPrimitive?.stringContentOrNull() ?: continue,
                                    args = contentBlock["input"]?.jsonObject ?: buildJsonObject {},
                                    toolCallId = contentBlock["id"]?.jsonPrimitive?.stringContentOrNull()
                                )
                            )
                        }
                    }
                    "content_block_delta" -> {
                        val delta = chunk["delta"]?.jsonObject ?: continue
                        delta["text"]?.jsonPrimitive?.stringContentOrNull()?.takeIf { it.isNotEmpty() }?.let {
                            emit(ChatChunk.TextDelta(it))
                        }
                    }
                    "message_stop" -> emit(ChatChunk.Done)
                }
            }
        }
    }

    override suspend fun countTokens(messages: List<Message>): Int {
        return messages.sumOf { it.content.length / 4 }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.applyHeaders() {
        header("x-api-key", apiKey)
        header("anthropic-version", "2023-06-01")
    }

    private fun buildBody(request: ChatRequest, stream: Boolean): JsonObject {
        return buildJsonObject {
            put("model", JsonPrimitive(model))
            put("max_tokens", JsonPrimitive(request.maxTokens))
            put("temperature", JsonPrimitive(request.temperature))
            put("stream", JsonPrimitive(stream))
            request.systemPrompt?.takeIf { it.isNotBlank() }?.let { put("system", JsonPrimitive(it)) }
            put("messages", buildJsonArray {
                request.messages.forEach { add(messageToAnthropic(it)) }
            })
            if (request.tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    request.tools.forEach { tool ->
                        add(buildJsonObject {
                            put("name", JsonPrimitive(tool.name))
                            put("description", JsonPrimitive(tool.description))
                            put("input_schema", tool.inputSchema)
                        })
                    }
                })
            }
        }
    }

    private fun messageToAnthropic(message: Message): JsonObject {
        return when (message) {
            is Message.User -> textMessage(role = "user", text = message.content)
            is Message.System -> textMessage(role = "user", text = message.content)
            is Message.Tool -> buildJsonObject {
                put("role", JsonPrimitive("user"))
                put("content", buildJsonArray {
                    add(buildJsonObject {
                        put("type", JsonPrimitive("tool_result"))
                        put("tool_use_id", JsonPrimitive(message.toolCallId))
                        put("content", JsonPrimitive(message.content))
                    })
                })
            }
            is Message.Assistant -> buildJsonObject {
                put("role", JsonPrimitive("assistant"))
                put("content", buildJsonArray {
                    if (message.content.isNotBlank()) {
                        add(buildJsonObject {
                            put("type", JsonPrimitive("text"))
                            put("text", JsonPrimitive(message.content))
                        })
                    }
                    message.toolCalls.forEach { toolCall ->
                        add(buildJsonObject {
                            put("type", JsonPrimitive("tool_use"))
                            put("id", JsonPrimitive(toolCall.id))
                            put("name", JsonPrimitive(toolCall.name))
                            put("input", toolCall.args)
                        })
                    }
                })
            }
        }
    }

    private fun textMessage(role: String, text: String): JsonObject {
        return buildJsonObject {
            put("role", JsonPrimitive(role))
            put("content", buildJsonArray {
                add(buildJsonObject {
                    put("type", JsonPrimitive("text"))
                    put("text", JsonPrimitive(text))
                })
            })
        }
    }

    private fun parseChatResponse(payload: JsonObject): ChatResponse {
        val contentBlocks = payload["content"]?.jsonArray.orEmpty()
        val text = contentBlocks.joinToString(separator = "") { block ->
            block.jsonObject["text"]?.jsonPrimitive?.stringContentOrNull().orEmpty()
        }.ifBlank { null }
        val toolCalls = contentBlocks.mapNotNull { block ->
            val objectBlock = block.jsonObject
            if (objectBlock["type"]?.jsonPrimitive?.stringContentOrNull() != "tool_use") return@mapNotNull null
            ToolCall(
                id = objectBlock["id"]?.jsonPrimitive?.stringContentOrNull() ?: "tool_use_${objectBlock.hashCode()}",
                name = objectBlock["name"]?.jsonPrimitive?.stringContentOrNull() ?: return@mapNotNull null,
                args = objectBlock["input"]?.jsonObject ?: buildJsonObject {}
            )
        }

        return ChatResponse(
            text = text,
            toolCalls = toolCalls,
            stopReason = payload["stop_reason"]?.jsonPrimitive?.stringContentOrNull(),
            usage = payload["usage"]?.jsonObject?.let {
                Usage(
                    inputTokens = it["input_tokens"]?.jsonPrimitive?.stringContentOrNull()?.toIntOrNull() ?: 0,
                    outputTokens = it["output_tokens"]?.jsonPrimitive?.stringContentOrNull()?.toIntOrNull() ?: 0
                )
            }
        )
    }

    private fun JsonPrimitive.stringContentOrNull(): String? {
        return runCatching { content }.getOrNull()
    }
}
