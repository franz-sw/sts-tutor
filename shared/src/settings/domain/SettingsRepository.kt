package de.franzsw.ststutor.settings.domain

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settingsState: Flow<SettingsState>
    val promptHistory: Flow<List<PromptHistoryEntry>>

    suspend fun updateTargetLanguage(language: String)
    suspend fun updateUserLanguage(language: String)
    suspend fun updateCefrLevel(level: CefrLevel)
    suspend fun updateProviderId(providerId: String)
    suspend fun updateModelName(modelName: String)
    suspend fun updateAdditionalSystemPrompt(prompt: String)
    suspend fun resetAdditionalSystemPrompt()
    suspend fun recordPromptHistory(text: String)
    suspend fun deletePromptHistoryEntry(id: String)
    suspend fun updateIncludeVocabularyInSession(enabled: Boolean)
    suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean)
    suspend fun updateSummarizationModelName(modelName: String)
    suspend fun saveApiKey(providerId: String, apiKey: String)
    suspend fun clearApiKey(providerId: String)
}
