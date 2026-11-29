package de.franzsw.ststutor.vocabulary.data

import de.franzsw.ststutor.vocabulary.domain.SessionVocabulary
import de.franzsw.ststutor.vocabulary.domain.VocabularyItem
import de.franzsw.ststutor.vocabulary.domain.VocabularyPracticeLog
import de.franzsw.ststutor.vocabulary.domain.VocabularyReinforcementEngine
import de.franzsw.ststutor.vocabulary.domain.VocabularyRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

class VocabularyRepositoryImpl(
    private val dao: VocabularyDao,
    private val engine: VocabularyReinforcementEngine,
) : VocabularyRepository {

    override fun observeVocabulary(targetLanguage: String): Flow<List<VocabularyItem>> =
        dao.observeByTargetLanguage(targetLanguage).map { entities ->
            entities.map { it.toDomain() }
        }

    override fun observePracticeLogs(vocabularyItemId: String): Flow<List<VocabularyPracticeLog>> =
        dao.observePracticeLogs(vocabularyItemId).map { entities ->
            entities.map { it.toDomain() }
        }

    override suspend fun getWordsForSession(
        targetLanguage: String,
        now: Instant,
        activeLimit: Int,
        maintenanceDueLimit: Int,
    ): SessionVocabulary {
        val normalizedLanguage = targetLanguage.trim()
        val active = if (activeLimit > 0) {
            dao.getActiveTargetingForSession(normalizedLanguage, activeLimit).map { it.toDomain() }
        } else {
            emptyList()
        }
        val maintenanceDue = if (maintenanceDueLimit > 0) {
            dao.getDueMaintenanceForSession(
                targetLanguage = normalizedLanguage,
                nowEpochMs = now.toEpochMilliseconds(),
                limit = maintenanceDueLimit,
            ).map { it.toDomain() }
        } else {
            emptyList()
        }
        return SessionVocabulary(
            activeTargeting = active,
            maintenanceDue = maintenanceDue,
        )
    }

    override suspend fun addUnknownWord(
        term: String,
        targetLanguage: String,
        userLanguage: String,
        explanation: String,
        now: Instant,
    ): VocabularyItem {
        val normalizedLanguage = targetLanguage.trim()
        val normalizedTerm = engine.normalizeTerm(term)
        val existing = dao.findByNormalizedTerm(normalizedTerm, normalizedLanguage)?.toDomain()
        val updated = engine.addUnknownWord(
            existing = existing,
            term = term,
            targetLanguage = normalizedLanguage,
            userLanguage = userLanguage,
            explanation = explanation,
            now = now,
        )
        dao.upsertItem(updated.toEntity())
        return updated
    }

    override suspend fun recordPractice(
        vocabularyItemId: String,
        contextNote: String?,
        now: Instant,
    ): VocabularyItem? {
        val existing = dao.findById(vocabularyItemId)?.toDomain() ?: return null
        val result = engine.recordPractice(
            item = existing,
            now = now,
            contextNote = contextNote,
        )
        dao.upsertItem(result.updatedItem.toEntity())
        dao.insertPracticeLog(result.log.toEntity())
        return result.updatedItem
    }

    override suspend fun resetWord(
        vocabularyItemId: String,
        now: Instant,
    ): VocabularyItem? {
        val existing = dao.findById(vocabularyItemId)?.toDomain() ?: return null
        val reset = engine.resetWord(existing, now)
        dao.deleteLogsForItem(vocabularyItemId)
        dao.upsertItem(reset.toEntity())
        return reset
    }

    override suspend fun deleteWord(vocabularyItemId: String) {
        dao.deleteLogsForItem(vocabularyItemId)
        dao.deleteItemById(vocabularyItemId)
    }
}
