package de.franzsw.ststutor.vocabulary.domain

import kotlinx.coroutines.flow.Flow

data class ChatHistorySession(
    val id: String,
    val title: String,
    val targetLanguage: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

interface ChatHistoryPort {
    fun observeSessions(targetLanguage: String): Flow<List<ChatHistorySession>>
    suspend fun deleteSession(sessionId: String)
    suspend fun deleteAllSessions(targetLanguage: String)
}

data class LiveHistorySummary(
    val id: String,
    val targetLanguage: String,
    val topic: String,
    val summary: String,
    val createdAtEpochMs: Long,
)

interface LiveHistoryPort {
    fun observeSummaries(targetLanguage: String): Flow<List<LiveHistorySummary>>
    suspend fun deleteSummary(summaryId: String)
    suspend fun deleteAllSummaries(targetLanguage: String)
}
