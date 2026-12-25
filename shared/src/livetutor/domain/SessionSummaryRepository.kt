package de.franzsw.ststutor.livetutor.domain

import kotlinx.coroutines.flow.Flow

interface SessionSummaryRepository {
    fun observeByTargetLanguage(targetLanguage: String): Flow<List<SessionSummary>>
    suspend fun save(summary: SessionSummary)
    suspend fun deleteById(id: String)
    suspend fun deleteAllByTargetLanguage(targetLanguage: String)
}
