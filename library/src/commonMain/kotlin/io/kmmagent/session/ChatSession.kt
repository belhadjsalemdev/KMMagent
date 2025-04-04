package io.kmmagent.session

import io.kmmagent.api.AgentConfig
import io.kmmagent.models.Message
import io.kmmagent.orchestrator.AgentEvent
import io.kmmagent.orchestrator.AgentResult
import io.kmmagent.orchestrator.Orchestrator
import kotlinx.coroutines.flow.Flow
import kotlin.time.TimeSource

/**
 * A stateful chat session that persists conversation history across multiple turns.
 *
 * Internally each [send] / [stream] call routes through [Orchestrator] using a stable
 * [sessionId] so the context manager manages the window automatically.
 *
 * Usage:
 * ```kotlin
 * val chat = agent.startChat()
 * val reply1 = chat.send("What is Kotlin?")
 * val reply2 = chat.send("Give me a code example.")   // remembers context
 * println(chat.getHistory())
 * ```
 */
class ChatSession internal constructor(
    private val config: AgentConfig,
    val sessionId: String = generateId()
) {
    private val orchestrator = Orchestrator(config)

    /**
     * Send a message and wait for the full reply.
     */
    suspend fun send(message: String): AgentResult =
        orchestrator.run(message, sessionId)

    /**
     * Send a message and receive a real-time [Flow] of [AgentEvent]s.
     * History is preserved between calls.
     */
    fun stream(message: String): Flow<AgentEvent> =
        orchestrator.stream(message, sessionId)

    /**
     * Returns the current conversation history (all messages so far).
     */
    suspend fun getHistory(): List<Message> =
        config.sessionStore.load(sessionId)?.history ?: emptyList()

    /**
     * Clears the conversation history. The next [send] / [stream] starts fresh.
     */
    suspend fun clear() {
        config.sessionStore.delete(sessionId)
    }

    companion object {
        private var counter = 0
        private fun generateId(): String {
            counter++
            val mark = TimeSource.Monotonic.markNow().hashCode()
            return "chat-$counter-${mark.toString(16)}"
        }
    }
}
