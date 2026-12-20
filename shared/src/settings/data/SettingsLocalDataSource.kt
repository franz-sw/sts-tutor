package de.franzsw.ststutor.settings.data

import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.PromptHistoryEntry
import kotlinx.coroutines.flow.Flow

interface SettingsLocalDataSource {
    val settings: Flow<AppSettings>
    val promptHistory: Flow<List<PromptHistoryEntry>>

    suspend fun updateTargetLanguage(language: String)
    suspend fun updateUserLanguage(language: String)
    suspend fun updateCefrLevel(level: CefrLevel)
    suspend fun updateProviderId(providerId: String)
    suspend fun updateModelName(modelName: String)
    suspend fun updateAdditionalSystemPrompt(prompt: String)
    suspend fun resetAdditionalSystemPrompt()
    suspend fun savePromptHistory(entries: List<PromptHistoryEntry>)
    suspend fun updateIncludeVocabularyInSession(enabled: Boolean)
    suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean)
    suspend fun updateSummarizationModelName(modelName: String)
}
