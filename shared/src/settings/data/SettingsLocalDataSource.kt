package de.franzsw.ststutor.settings.data

import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import kotlinx.coroutines.flow.Flow

interface SettingsLocalDataSource {
    val settings: Flow<AppSettings>

    suspend fun updateTargetLanguage(language: String)
    suspend fun updateUserLanguage(language: String)
    suspend fun updateCefrLevel(level: CefrLevel)
    suspend fun updateProviderId(providerId: String)
    suspend fun updateModelName(modelName: String)
    suspend fun updateAdditionalSystemPrompt(prompt: String)
    suspend fun resetAdditionalSystemPrompt()
    suspend fun updateIncludeVocabularyInSession(enabled: Boolean)
}
