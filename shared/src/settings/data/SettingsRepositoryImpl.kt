package de.franzsw.ststutor.settings.data

import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import de.franzsw.ststutor.settings.domain.SettingsRepository
import de.franzsw.ststutor.settings.domain.SettingsState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

class SettingsRepositoryImpl(
    private val localDataSource: SettingsLocalDataSource,
    private val credentialStore: SecureCredentialStore,
) : SettingsRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override val settingsState: Flow<SettingsState> =
        localDataSource.settings
            .flatMapLatest { appSettings ->
                credentialStore.observeHasKey(appSettings.providerId)
                    .map { hasKey ->
                        SettingsState(
                            settings = appSettings,
                            hasApiKey = hasKey,
                        )
                    }
            }
            .distinctUntilChanged()

    override suspend fun updateTargetLanguage(language: String) {
        val trimmed = language.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateTargetLanguage(trimmed)
        }
    }

    override suspend fun updateUserLanguage(language: String) {
        val trimmed = language.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateUserLanguage(trimmed)
        }
    }

    override suspend fun updateCefrLevel(level: CefrLevel) {
        localDataSource.updateCefrLevel(level)
    }

    override suspend fun updateProviderId(providerId: String) {
        val trimmed = providerId.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateProviderId(trimmed)
        }
    }

    override suspend fun updateModelName(modelName: String) {
        val trimmed = modelName.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateModelName(trimmed)
        }
    }

    override suspend fun updateAdditionalSystemPrompt(prompt: String) {
        localDataSource.updateAdditionalSystemPrompt(prompt.ifBlank { "" })
    }

    override suspend fun resetAdditionalSystemPrompt() {
        localDataSource.resetAdditionalSystemPrompt()
    }

    override suspend fun updateIncludeVocabularyInSession(enabled: Boolean) {
        localDataSource.updateIncludeVocabularyInSession(enabled)
    }

    override suspend fun saveApiKey(providerId: String, apiKey: String) {
        val trimmedProvider = providerId.trim()
        val trimmedKey = apiKey.trim()
        if (trimmedProvider.isNotEmpty() && trimmedKey.isNotEmpty()) {
            credentialStore.saveApiKey(trimmedProvider, trimmedKey)
        }
    }

    override suspend fun clearApiKey(providerId: String) {
        val trimmedProvider = providerId.trim()
        if (trimmedProvider.isNotEmpty()) {
            credentialStore.clearApiKey(trimmedProvider)
        }
    }
}
