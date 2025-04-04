package io.kmmagent.context

import io.kmmagent.models.Message

interface ContextManager {
    suspend fun fitMessages(
        messages: List<Message>,
        maxTokens: Int,
        countTokens: suspend (List<Message>) -> Int
    ): List<Message>
}

class SlidingWindowContextManager(
    private val preserveFirstMessages: Int = 2,
    private val preserveLastMessages: Int = 12
) : ContextManager {
    override suspend fun fitMessages(
        messages: List<Message>,
        maxTokens: Int,
        countTokens: suspend (List<Message>) -> Int
    ): List<Message> {
        if (messages.isEmpty() || countTokens(messages) <= maxTokens) {
            return messages
        }

        val first = messages.take(preserveFirstMessages)
        val remaining = messages.drop(preserveFirstMessages)
        val tail = remaining.takeLast(preserveLastMessages).toMutableList()
        val result = (first + tail).distinctPreservingOrder()

        if (countTokens(result) <= maxTokens) {
            return result
        }

        while (tail.isNotEmpty() && countTokens(first + tail) > maxTokens) {
            tail.removeAt(0)
        }

        return (first + tail).distinctPreservingOrder()
    }

    private fun List<Message>.distinctPreservingOrder(): List<Message> {
        val seen = mutableSetOf<Message>()
        return filter { seen.add(it) }
    }
}

class SummarizingContextManager(
    private val fallback: ContextManager = SlidingWindowContextManager()
) : ContextManager {
    override suspend fun fitMessages(
        messages: List<Message>,
        maxTokens: Int,
        countTokens: suspend (List<Message>) -> Int
    ): List<Message> {
        return fallback.fitMessages(messages, maxTokens, countTokens)
    }
}
