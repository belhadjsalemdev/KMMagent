package io.kmmagent.providers

import io.ktor.client.HttpClient

enum class OpenAiEndpoint {
    OPENAI,
    AZURE,
    OPENAI_COMPATIBLE
}

class OpenAiProvider(
    apiKey: String,
    model: String = "gpt-4o",
    private val endpoint: OpenAiEndpoint = OpenAiEndpoint.OPENAI,
    baseUrl: String = when (endpoint) {
        OpenAiEndpoint.OPENAI -> "https://api.openai.com/v1"
        OpenAiEndpoint.AZURE -> "https://api.openai.com/v1"
        OpenAiEndpoint.OPENAI_COMPATIBLE -> "https://api.openai.com/v1"
    },
    httpClient: HttpClient? = null
) : BaseOpenAiProvider(
    apiKey = apiKey,
    model = model,
    baseUrl = baseUrl,
    httpClient = httpClient
) {

    override val name: String = "OpenAI ($model) [${endpoint.name}]"
}
