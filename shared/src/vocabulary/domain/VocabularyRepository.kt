package de.franzsw.ststutor.vocabulary.domain

import kotlinx.coroutines.flow.Flow
import kotlin.time.Clock
import kotlin.time.Instant

interface VocabularyRepository {
    fun observeVocabulary(targetLanguage: String): Flow<List<VocabularyItem>>

    fun observePracticeLogs(vocabularyItemId: String): Flow<List<VocabularyPracticeLog>>

    suspend fun getWordsForSession(
        targetLanguage: String,
        now: Instant = Clock.System.now(),
        activeLimit: Int = 5,
        maintenanceDueLimit: Int = 3,
    ): SessionVocabulary

    suspend fun addUnknownWord(
        term: String,
        targetLanguage: String,
        userLanguage: String,
        explanation: String,
        now: Instant = Clock.System.now(),
    ): VocabularyItem

    suspend fun recordPractice(
        vocabularyItemId: String,
        contextNote: String? = null,
        now: Instant = Clock.System.now(),
    ): VocabularyItem?

    suspend fun resetWord(
        vocabularyItemId: String,
        now: Instant = Clock.System.now(),
    ): VocabularyItem?

    suspend fun deleteWord(vocabularyItemId: String)
}
