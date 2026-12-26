package de.franzsw.ststutor.livetutor.domain

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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
    val reasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
    val summarizationReasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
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
    fun observeDailyUsage(modelName: String): Flow<UsageMetrics> =
        observeDailyUsageSeconds(modelName).map { UsageMetrics(seconds = it) }
    suspend fun addUsage(modelName: String, seconds: Long)
    suspend fun recordStsUsage(modelName: String, metrics: UsageMetrics) {
        if (metrics.seconds > 0L) {
            addUsage(modelName, metrics.seconds)
        }
    }
    suspend fun computeStsCostUsd(
        providerId: String,
        modelName: String,
        metrics: UsageMetrics,
        reportedCostUsd: Double? = null,
    ): Double? = null
}
