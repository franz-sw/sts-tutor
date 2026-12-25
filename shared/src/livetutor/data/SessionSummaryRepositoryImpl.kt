package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.SessionSummary
import de.franzsw.ststutor.livetutor.domain.SessionSummaryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SessionSummaryRepositoryImpl(
    private val dao: SessionSummaryDao,
) : SessionSummaryRepository {
    override fun observeByTargetLanguage(targetLanguage: String): Flow<List<SessionSummary>> =
        dao.observeByTargetLanguage(targetLanguage).map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun save(summary: SessionSummary) {
        dao.insertAndPrune(summary.toEntity())
    }

    override suspend fun deleteById(id: String) {
        dao.deleteById(id)
    }

    override suspend fun deleteAllByTargetLanguage(targetLanguage: String) {
        dao.deleteAllByTargetLanguage(targetLanguage)
    }
}

internal fun SessionSummaryEntity.toDomain(): SessionSummary = SessionSummary(
    id = id,
    targetLanguage = targetLanguage,
    topic = topic,
    summary = summary,
    createdAtEpochMs = createdAtEpochMs,
)

internal fun SessionSummary.toEntity(): SessionSummaryEntity = SessionSummaryEntity(
    id = id,
    targetLanguage = targetLanguage,
    topic = topic,
    summary = summary,
    createdAtEpochMs = createdAtEpochMs,
)
