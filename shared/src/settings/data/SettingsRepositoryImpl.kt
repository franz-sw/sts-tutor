package de.franzsw.ststutor.settings.data

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.CustomModel
import de.franzsw.ststutor.settings.domain.ModelRole
import de.franzsw.ststutor.settings.domain.PromptHistoryEntry
import de.franzsw.ststutor.settings.domain.ProviderCatalog
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import de.franzsw.ststutor.settings.domain.SettingsRepository
import de.franzsw.ststutor.settings.domain.SettingsState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

class SettingsRepositoryImpl(
    private val localDataSource: SettingsLocalDataSource,
    private val credentialStore: SecureCredentialStore,
    private val providerCatalog: ProviderCatalog? = null,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : SettingsRepository {

    private var nextEntryCounter = 0L

    @OptIn(ExperimentalCoroutinesApi::class)
    override val settingsState: Flow<SettingsState> =
        localDataSource.settings
            .flatMapLatest { appSettings ->
                val providerIds = (
                    providerCatalog?.availableProviders()?.map { it.id }.orEmpty() +
                        appSettings.providerId +
                        AppSettings.OPENROUTER_PROVIDER_ID +
                        appSettings.chatSttProviderId +
                        appSettings.chatTtsProviderId +
                        appSettings.chatAgentProviderId
                    )
                    .filter { it.isNotBlank() }
                    .distinct()

                if (providerIds.isEmpty()) {
                    flowOf(
                        SettingsState(
                            settings = appSettings,
                            hasApiKey = false,
                            providerKeyStatus = emptyMap(),
                        ),
                    )
                } else {
                    val keyFlows = providerIds.map { id ->
                        credentialStore.observeHasKey(id).map { hasKey -> id to hasKey }
                    }
                    combine(keyFlows) { pairs ->
                        val statusMap = pairs.toMap()
                        SettingsState(
                            settings = appSettings,
                            hasApiKey = statusMap[appSettings.providerId] ?: false,
                            providerKeyStatus = statusMap,
                        )
                    }
                }
            }
            .distinctUntilChanged()

    override val promptHistory: Flow<List<PromptHistoryEntry>> =
        localDataSource.promptHistory.distinctUntilChanged()

    override val chatPromptHistory: Flow<List<PromptHistoryEntry>> =
        localDataSource.chatPromptHistory.distinctUntilChanged()

    override val customModels: Flow<List<CustomModel>> =
        localDataSource.customModels.distinctUntilChanged()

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

    override suspend fun updateStsReasoningEffort(effort: ReasoningEffort) {
        localDataSource.updateStsReasoningEffort(effort)
    }

    override suspend fun updateAdditionalSystemPrompt(prompt: String) {
        localDataSource.updateAdditionalSystemPrompt(prompt.ifBlank { "" })
    }

    override suspend fun resetAdditionalSystemPrompt() {
        localDataSource.resetAdditionalSystemPrompt()
    }

    override suspend fun recordPromptHistory(text: String) {
        if (text.isBlank() || text == AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT) return
        val current = localDataSource.promptHistory.first()
        val existing = current.firstOrNull { it.text == text }
        val savedAt = nowEpochMs()
        val entry = PromptHistoryEntry(
            id = existing?.id ?: "$savedAt-${nextEntryCounter++}",
            text = text,
            savedAtEpochMs = savedAt,
        )
        val updated = listOf(entry) + current.filterNot { it.text == text }
        localDataSource.savePromptHistory(updated)
    }

    override suspend fun deletePromptHistoryEntry(id: String) {
        val current = localDataSource.promptHistory.first()
        val updated = current.filterNot { it.id == id }
        if (updated.size != current.size) {
            localDataSource.savePromptHistory(updated)
        }
    }

    override suspend fun updateIncludeVocabularyInSession(enabled: Boolean) {
        localDataSource.updateIncludeVocabularyInSession(enabled)
    }

    override suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean) {
        localDataSource.updateUseAdditionalSystemPrompt(enabled)
    }

    override suspend fun updateSummarizationModelName(modelName: String) {
        val trimmed = modelName.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateSummarizationModelName(trimmed)
        }
    }

    override suspend fun updateSummarizationReasoningEffort(effort: ReasoningEffort) {
        localDataSource.updateSummarizationReasoningEffort(effort)
    }

    override suspend fun updateSummarizationSystemPrompt(prompt: String) {
        localDataSource.updateSummarizationSystemPrompt(prompt.ifBlank { "" })
    }

    override suspend fun resetSummarizationSystemPrompt() {
        localDataSource.resetSummarizationSystemPrompt()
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

    override suspend fun updateChatSttProviderId(providerId: String) {
        val trimmed = providerId.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateChatSttProviderId(trimmed)
        }
    }

    override suspend fun updateChatSttModelName(modelName: String) {
        val trimmed = modelName.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateChatSttModelName(trimmed)
        }
    }

    override suspend fun updateChatTtsProviderId(providerId: String) {
        val trimmed = providerId.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateChatTtsProviderId(trimmed)
        }
    }

    override suspend fun updateChatTtsModelName(modelName: String) {
        val trimmed = modelName.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateChatTtsModelName(trimmed)
        }
    }

    override suspend fun updateChatTtsVoiceId(voiceId: String) {
        val trimmed = voiceId.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateChatTtsVoiceId(trimmed)
        }
    }

    override suspend fun updateChatAgentProviderId(providerId: String) {
        val trimmed = providerId.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateChatAgentProviderId(trimmed)
        }
    }

    override suspend fun updateChatAgentModelName(modelName: String) {
        val trimmed = modelName.trim()
        if (trimmed.isNotEmpty()) {
            localDataSource.updateChatAgentModelName(trimmed)
        }
    }

    override suspend fun updateChatAgentReasoningEffort(effort: ReasoningEffort) {
        localDataSource.updateChatAgentReasoningEffort(effort)
    }

    override suspend fun updateChatAutoPlayReplies(enabled: Boolean) {
        localDataSource.updateChatAutoPlayReplies(enabled)
    }

    override suspend fun updateChatContextMessageLimit(limit: Int?) {
        localDataSource.updateChatContextMessageLimit(limit?.takeIf { it > 0 })
    }

    override suspend fun updateChatIncludeVocabulary(enabled: Boolean) {
        localDataSource.updateChatIncludeVocabulary(enabled)
    }

    override suspend fun updateChatSaveSessionPermanently(enabled: Boolean) {
        localDataSource.updateChatSaveSessionPermanently(enabled)
    }

    override suspend fun updateChatAdditionalSystemPrompt(prompt: String) {
        localDataSource.updateChatAdditionalSystemPrompt(prompt.ifBlank { "" })
    }

    override suspend fun resetChatAdditionalSystemPrompt() {
        localDataSource.resetChatAdditionalSystemPrompt()
    }

    override suspend fun recordChatPromptHistory(text: String) {
        if (text.isBlank() || text == AppSettings.DEFAULT_CHAT_ADDITIONAL_SYSTEM_PROMPT) return
        val current = localDataSource.chatPromptHistory.first()
        val existing = current.firstOrNull { it.text == text }
        val savedAt = nowEpochMs()
        val entry = PromptHistoryEntry(
            id = existing?.id ?: "$savedAt-${nextEntryCounter++}",
            text = text,
            savedAtEpochMs = savedAt,
        )
        val updated = listOf(entry) + current.filterNot { it.text == text }
        localDataSource.saveChatPromptHistory(updated)
    }

    override suspend fun deleteChatPromptHistoryEntry(id: String) {
        val current = localDataSource.chatPromptHistory.first()
        val updated = current.filterNot { it.id == id }
        if (updated.size != current.size) {
            localDataSource.saveChatPromptHistory(updated)
        }
    }

    override suspend fun saveCustomModel(model: CustomModel) {
        val id = model.id.trim()
        val providerId = model.providerId.trim()
        if (id.isEmpty() || providerId.isEmpty()) return
        val normalized = model.copy(
            id = id,
            displayName = model.displayName.trim().ifEmpty { id },
            providerId = providerId,
            pricing = model.pricing?.takeIf { it.hasAnyRate },
        )
        val current = localDataSource.customModels.first()
        val filtered = current.filterNot {
            it.providerId == normalized.providerId && it.role == normalized.role && it.id == normalized.id
        }
        localDataSource.saveCustomModels(listOf(normalized) + filtered)
    }

    override suspend fun deleteCustomModel(providerId: String, role: ModelRole, modelId: String) {
        val trimmedProvider = providerId.trim()
        val trimmedId = modelId.trim()
        if (trimmedProvider.isEmpty() || trimmedId.isEmpty()) return
        val current = localDataSource.customModels.first()
        val updated = current.filterNot {
            it.providerId == trimmedProvider && it.role == role && it.id == trimmedId
        }
        if (updated.size != current.size) {
            localDataSource.saveCustomModels(updated)
        }
    }
}
