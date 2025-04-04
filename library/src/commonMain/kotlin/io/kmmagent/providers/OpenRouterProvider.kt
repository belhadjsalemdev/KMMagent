package io.kmmagent.providers

import io.ktor.client.HttpClient

class OpenRouterProvider(
    apiKey: String,
    model: String = "nvidia/nemotron-3-super-120b-a12b:free",
    baseUrl: String = "https://openrouter.ai/api/v1",
    httpClient: HttpClient? = null
) : BaseOpenAiProvider(
    apiKey = apiKey,
    model = model,
    baseUrl = baseUrl,
    httpClient = httpClient
) {

    override val name: String = "OpenRouter ($model)"

    companion object {
        val FREE_MODELS = listOf(
            "nvidia/nemotron-3-super-120b-a12b:free",
            "google/gemma-2-9b-it:free",
            "meta-llama/llama-3.1-8b-instruct:free",
            "mistralai/mistral-7b-instruct:free"
        )
    }
}
