package io.kmmagent.providers

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OpenAiProviderTest {

    @Test
    fun `openai provider has correct name`() {
        val provider = OpenAiProvider(apiKey = "test-key", model = "gpt-4")
        
        assertTrue(provider.name.contains("gpt-4"))
        assertTrue(provider.name.contains("OPENAI"))
    }

    @Test
    fun `openai provider with azure has correct name`() {
        val provider = OpenAiProvider(
            apiKey = "test-key",
            model = "gpt-4",
            endpoint = OpenAiEndpoint.AZURE
        )
        
        assertTrue(provider.name.contains("AZURE"))
    }

    @Test
    fun `openai provider counts tokens`() = kotlinx.coroutines.runBlocking {
        val provider = OpenAiProvider(apiKey = "test-key")
        val tokens = provider.countTokens(listOf(io.kmmagent.models.Message.user("Hello world")))
        
        assertTrue(tokens >= 0)
    }
}

class ClaudeProviderTest {

    @Test
    fun `claude provider has correct name`() {
        val provider = ClaudeProvider(apiKey = "test-key", model = "claude-3")
        
        assertTrue(provider.name.contains("claude-3"))
    }

    @Test
    fun `claude provider counts tokens`() = kotlinx.coroutines.runBlocking {
        val provider = ClaudeProvider(apiKey = "test-key")
        val tokens = provider.countTokens(listOf(io.kmmagent.models.Message.user("Hello")))
        assertTrue(tokens >= 0)
    }
}

class GeminiProviderTest {

    @Test
    fun `gemini provider has correct name`() {
        val provider = GeminiProvider(apiKey = "test-key", model = "gemini-pro")
        
        assertTrue(provider.name.contains("gemini-pro"))
    }

    @Test
    fun `gemini provider returns stub response`() = kotlinx.coroutines.runBlocking {
        val provider = GeminiProvider(apiKey = "test-key")
        
        val request = io.kmmagent.models.ChatRequest(
            messages = listOf(io.kmmagent.models.Message.user("Hello")),
            maxTokens = 100
        )
        
        val response = provider.chat(request)
        
        assertTrue(response.text?.contains("HttpClient") == true)
    }
}

class CustomProviderTest {

    @Test
    fun `custom provider has correct name`() {
        val provider = CustomProvider(providerName = "MyProvider", endpoint = "https://api.example.com")
        
        assertEquals("MyProvider", provider.name)
    }

    @Test
    fun `custom provider builder works`() {
        val provider = CustomProvider.builder()
            .name("TestProvider")
            .endpoint("https://api.test.com/v1")
            .build()
        
        assertEquals("TestProvider", provider.name)
    }

    @Test
    fun `custom provider requires endpoint`() {
        val builder = CustomProvider.builder()
            .name("Test")
        
        val exception = runCatching { builder.build() }.exceptionOrNull()
        assertTrue(exception is IllegalArgumentException)
    }

    @Test
    fun `custom provider returns stub response`() = kotlinx.coroutines.runBlocking {
        val provider = CustomProvider(providerName = "Test", endpoint = "https://api.test.com")
        
        val request = io.kmmagent.models.ChatRequest(
            messages = listOf(io.kmmagent.models.Message.user("Hello")),
            maxTokens = 100
        )
        
        val response = provider.chat(request)
        
        assertTrue(response.text?.contains("HttpClient") == true)
    }
}
