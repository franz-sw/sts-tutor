package de.franzsw.ststutor.chat.domain

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.usage.domain.UsageCategory
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import kotlinx.coroutines.flow.Flow

data class ChatSettings(
    val targetLanguage: String,
    val userLanguage: String,
    val cefrLevelCode: String,
    val sttProviderId: String,
    val sttModelName: String,
    val sttApiKey: String?,
    val ttsProviderId: String,
    val ttsModelName: String,
    val ttsVoiceId: String,
    val ttsApiKey: String?,
    val agentProviderId: String,
    val agentModelName: String,
    val agentApiKey: String?,
    val autoPlayReplies: Boolean,
    val includeVocabulary: Boolean,
    val saveSessionPermanently: Boolean,
    val additionalSystemPrompt: String,
    val isReadyForChat: Boolean,
    val agentReasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
    val contextMessageLimit: Int? = null,
)

interface ChatSettingsPort {
    suspend fun getCurrentSettings(): ChatSettings
    fun observeSettings(): Flow<ChatSettings>
    suspend fun updateIncludeVocabulary(enabled: Boolean)
    suspend fun updateSaveSessionPermanently(enabled: Boolean)
}

data class ChatVocabularyEntry(
    val term: String,
    val explanation: String,
    val practiceCount: Int,
)

data class ChatSessionVocabulary(
    val activeTargeting: List<ChatVocabularyEntry> = emptyList(),
    val maintenanceDue: List<ChatVocabularyEntry> = emptyList(),
)

interface ChatVocabularyPort {
    suspend fun getSessionVocabulary(targetLanguage: String): ChatSessionVocabulary
    suspend fun addUnknownWord(
        term: String,
        targetLanguage: String,
        userLanguage: String,
        explanation: String,
    )
    suspend fun recordPracticeByTerm(
        term: String,
        targetLanguage: String,
        contextNote: String?,
    )
}

interface ChatUsagePort {
    fun observeDailyUsage(): Flow<UsageMetrics>
    suspend fun computeAndRecord(
        category: UsageCategory,
        providerId: String,
        modelName: String,
        metrics: UsageMetrics,
        reportedCostUsd: Double? = null,
    ): UsageMetrics
}
