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
import io.ktor.client.request.HttpRequestBuilder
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

abstract class BaseOpenAiProvider(
    protected val apiKey: String,
    protected val model: String,
    private val baseUrl: String,
    private val chatPath: String = "/chat/completions",
    private val httpClient: HttpClient? = null
) : LlmProvider {

    protected val client: HttpClient = httpClient ?: HttpClient {
        install(HttpTimeout) {
            requestTimeoutMillis = 120_000
            connectTimeoutMillis = 30_000
            socketTimeoutMillis = 120_000
        }
        expectSuccess = false
    }

    protected val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    override suspend fun chat(request: ChatRequest): ChatResponse {
        val response = client.post("$baseUrl$chatPath") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            applyHeaders(this)
            setBody(buildRequestBody(request, stream = false).toString())
        }

        val responseText = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw ApiException(response.status.value, responseText.ifBlank { "OpenAI-compatible API request failed" })
        }

        return parseChatResponse(json.parseToJsonElement(responseText).jsonObject)
    }

    override fun stream(request: ChatRequest): Flow<ChatChunk> = flow {
        val statement = client.preparePost("$baseUrl$chatPath") {
            header(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            applyHeaders(this)
            setBody(buildRequestBody(request, stream = true).toString())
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
                if (payload == "[DONE]") {
                    emit(ChatChunk.Done)
                    continue
                }

                val chunkJson = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: continue
                val choice = chunkJson["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: continue
                val delta = choice["delta"]?.jsonObject ?: continue

                delta["content"]?.jsonPrimitive?.stringContentOrNull()?.takeIf { it.isNotEmpty() }?.let {
                    emit(ChatChunk.TextDelta(it))
                }

                delta["tool_calls"]?.jsonArray?.forEach { entry ->
                    val toolObject = entry.jsonObject
                    val function = toolObject["function"]?.jsonObject ?: return@forEach
                    val toolName = function["name"]?.jsonPrimitive?.stringContentOrNull() ?: return@forEach
                    val rawArguments = function["arguments"]?.jsonPrimitive?.stringContentOrNull() ?: "{}"
                    emit(
                        ChatChunk.ToolCallDelta(
                            toolName = toolName,
                            args = parseArguments(rawArguments),
                            toolCallId = toolObject["id"]?.jsonPrimitive?.stringContentOrNull()
                        )
                    )
                }

                if (choice["finish_reason"]?.jsonPrimitive?.stringContentOrNull() != null) {
                    emit(ChatChunk.Done)
                }
            }
        }
    }

    override suspend fun countTokens(messages: List<Message>): Int {
        return messages.sumOf { it.content.length / 4 }
    }

    protected open suspend fun applyHeaders(builder: HttpRequestBuilder) {
        builder.header(HttpHeaders.Authorization, "Bearer $apiKey")
        builder.header(HttpHeaders.Accept, ContentType.Application.Json.toString())
    }

    protected open fun buildRequestBody(request: ChatRequest, stream: Boolean): JsonObject {
        return buildJsonObject {
            put("model", JsonPrimitive(model))
            put("messages", messagesToJson(request.messages))
            put("max_tokens", JsonPrimitive(request.maxTokens))
            put("temperature", JsonPrimitive(request.temperature))
            put("stream", JsonPrimitive(stream))
            request.systemPrompt?.takeIf { it.isNotBlank() }?.let { put("system", JsonPrimitive(it)) }
            if (request.tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    request.tools.forEach { tool ->
                        add(buildJsonObject {
                            put("type", JsonPrimitive("function"))
                            put("function", buildJsonObject {
                                put("name", JsonPrimitive(tool.name))
                                put("description", JsonPrimitive(tool.description))
                                put("parameters", tool.inputSchema)
                            })
                        })
                    }
                })
            }
        }
    }

    protected fun messagesToJson(messages: List<Message>) = buildJsonArray {
        messages.forEach { message ->
            add(
                when (message) {
                    is Message.User -> buildJsonObject {
                        put("role", JsonPrimitive(message.role))
                        put("content", JsonPrimitive(message.content))
                    }
                    is Message.System -> buildJsonObject {
                        put("role", JsonPrimitive(message.role))
                        put("content", JsonPrimitive(message.content))
                    }
                    is Message.Tool -> buildJsonObject {
                        put("role", JsonPrimitive(message.role))
                        put("content", JsonPrimitive(message.content))
                        put("tool_call_id", JsonPrimitive(message.toolCallId))
                    }
                    is Message.Assistant -> buildJsonObject {
                        put("role", JsonPrimitive(message.role))
                        put("content", JsonPrimitive(message.content))
                        if (message.toolCalls.isNotEmpty()) {
                            put("tool_calls", buildJsonArray {
                                message.toolCalls.forEach { call ->
                                    add(toolCallToJson(call))
                                }
                            })
                        }
                    }
                }
            )
        }
    }

    protected fun parseChatResponse(payload: JsonObject): ChatResponse {
        val choice = payload["choices"]?.jsonArray?.firstOrNull()?.jsonObject
        val message = choice?.get("message")?.jsonObject
        val content = when (val rawContent = message?.get("content")) {
            is JsonPrimitive -> rawContent.stringContentOrNull()
            is JsonArray -> rawContent.joinToString(separator = "") { element ->
                element.jsonObject["text"]?.jsonPrimitive?.stringContentOrNull().orEmpty()
            }.ifBlank { null }
            else -> null
        }
        val toolCalls = message?.get("tool_calls")?.jsonArray?.mapNotNull { toolCall ->
            toolCallFromJson(toolCall.jsonObject)
        }.orEmpty()
        val usage = payload["usage"]?.jsonObject?.let {
            Usage(
                inputTokens = it["prompt_tokens"]?.jsonPrimitive?.stringContentOrNull()?.toIntOrNull()
                    ?: it["input_tokens"]?.jsonPrimitive?.stringContentOrNull()?.toIntOrNull()
                    ?: 0,
                outputTokens = it["completion_tokens"]?.jsonPrimitive?.stringContentOrNull()?.toIntOrNull()
                    ?: it["output_tokens"]?.jsonPrimitive?.stringContentOrNull()?.toIntOrNull()
                    ?: 0
            )
        }

        return ChatResponse(
            text = content,
            toolCalls = toolCalls,
            stopReason = choice?.get("finish_reason")?.jsonPrimitive?.stringContentOrNull(),
            usage = usage
        )
    }

    protected fun toolCallToJson(call: ToolCall): JsonObject {
        return buildJsonObject {
            put("id", JsonPrimitive(call.id))
            put("type", JsonPrimitive("function"))
            put("function", buildJsonObject {
                put("name", JsonPrimitive(call.name))
                put("arguments", JsonPrimitive(call.args.toString()))
            })
        }
    }

    protected fun toolCallFromJson(toolCall: JsonObject): ToolCall? {
        val function = toolCall["function"]?.jsonObject ?: return null
        val name = function["name"]?.jsonPrimitive?.stringContentOrNull() ?: return null
        return ToolCall(
            id = toolCall["id"]?.jsonPrimitive?.stringContentOrNull() ?: "call_${name.hashCode()}",
            name = name,
            args = parseArguments(function["arguments"]?.jsonPrimitive?.stringContentOrNull() ?: "{}")
        )
    }

    protected fun parseArguments(rawArguments: String): JsonObject {
        return runCatching { json.parseToJsonElement(rawArguments).jsonObject }
            .getOrElse { buildJsonObject {} }
    }

    protected fun JsonPrimitive.stringContentOrNull(): String? {
        return runCatching { content }.getOrNull()
    }
}
