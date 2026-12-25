package de.franzsw.ststutor.livetutor.domain

import kotlinx.coroutines.flow.Flow

data class TutorSessionSettings(
    val targetLanguage: String,
    val userLanguage: String,
    val cefrLevelCode: String,
    val providerId: String,
    val modelName: String,
    val apiKey: String?,
    val additionalSystemPrompt: String = "",
    val includeVocabularyInSession: Boolean = true,
    val useAdditionalSystemPrompt: Boolean = true,
    val summarizationModelName: String = "",
    val summarizationSystemPrompt: String = "",
)

data class TutorVocabularyEntry(
    val id: String,
    val term: String,
    val explanation: String,
    val practiceCount: Int,
    val targetCount: Int = DEFAULT_TARGET_COUNT,
) {
    companion object {
        const val DEFAULT_TARGET_COUNT = 3
    }
}

data class TutorSessionVocabulary(
    val activeTargeting: List<TutorVocabularyEntry> = emptyList(),
    val maintenanceDue: List<TutorVocabularyEntry> = emptyList(),
)

data class TutorPracticeOutcome(
    val term: String,
    val practiceCount: Int,
    val targetCount: Int = TutorVocabularyEntry.DEFAULT_TARGET_COUNT,
    val movedToMaintenance: Boolean,
)

interface TutorSettingsPort {
    suspend fun getCurrentSettings(): TutorSessionSettings
    fun observeSettings(): Flow<TutorSessionSettings>
    suspend fun updateIncludeVocabularyInSession(enabled: Boolean)
    suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean)
}

interface TutorVocabularyPort {
    suspend fun getSessionVocabulary(targetLanguage: String): TutorSessionVocabulary

    suspend fun addUnknownWord(
        term: String,
        targetLanguage: String,
        userLanguage: String,
        explanation: String,
    ): TutorVocabularyEntry

    suspend fun recordPracticeByTerm(
        term: String,
        targetLanguage: String,
        contextNote: String? = null,
    ): TutorPracticeOutcome?
}

interface TutorUsagePort {
    fun observeDailyUsageSeconds(modelName: String): Flow<Long>
    suspend fun addUsage(modelName: String, seconds: Long)
}
