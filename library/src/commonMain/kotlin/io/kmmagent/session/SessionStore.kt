package io.kmmagent.session

interface SessionStore {
    suspend fun save(session: AgentSession)
    suspend fun load(id: String): AgentSession?
    suspend fun list(): List<AgentSession>
    suspend fun delete(id: String)
}
