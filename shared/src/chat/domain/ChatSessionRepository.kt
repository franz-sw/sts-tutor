package de.franzsw.ststutor.chat.domain

import kotlinx.coroutines.flow.Flow

interface ChatSessionRepository {
    fun observeSessions(): Flow<List<ChatSession>>
    fun observeSessionsByTargetLanguage(targetLanguage: String): Flow<List<ChatSession>>
    fun observeMessages(sessionId: String): Flow<List<ChatMessage>>
    suspend fun getSession(sessionId: String): ChatSession?
    suspend fun getSessionIdsByTargetLanguage(targetLanguage: String): List<String>
    suspend fun getMessages(sessionId: String): List<ChatMessage>
    suspend fun createSession(session: ChatSession)
    suspend fun updateSessionTitleAndTimestamp(sessionId: String, title: String, updatedAtEpochMs: Long)
    suspend fun updateSessionTimestamp(sessionId: String, updatedAtEpochMs: Long)
    suspend fun insertMessage(message: ChatMessage)
    suspend fun deleteSession(sessionId: String)
    suspend fun deleteSessionsByTargetLanguage(targetLanguage: String)
}
