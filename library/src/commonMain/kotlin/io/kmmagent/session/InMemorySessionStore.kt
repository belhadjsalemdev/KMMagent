package io.kmmagent.session

class InMemorySessionStore : SessionStore {
    private val sessions = linkedMapOf<String, AgentSession>()

    override suspend fun save(session: AgentSession) {
        sessions[session.id] = session
    }

    override suspend fun load(id: String): AgentSession? = sessions[id]

    override suspend fun list(): List<AgentSession> = sessions.values.toList()

    override suspend fun delete(id: String) {
        sessions.remove(id)
    }
}
