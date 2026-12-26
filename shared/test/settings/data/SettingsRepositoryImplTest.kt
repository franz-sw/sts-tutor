package de.franzsw.ststutor.settings.data

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.pricing.ModelPricing
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.CustomModel
import de.franzsw.ststutor.settings.domain.ModelRole
import de.franzsw.ststutor.settings.domain.PromptHistoryEntry
import de.franzsw.ststutor.settings.domain.ProviderCatalog
import de.franzsw.ststutor.settings.domain.ProviderModelOption
import de.franzsw.ststutor.settings.domain.ProviderOption
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsRepositoryImplTest {

    private class FakeSettingsLocalDataSource : SettingsLocalDataSource {
        private val state = MutableStateFlow(AppSettings())
        private val history = MutableStateFlow<List<PromptHistoryEntry>>(emptyList())
        private val chatHistory = MutableStateFlow<List<PromptHistoryEntry>>(emptyList())
        private val customModelsState = MutableStateFlow<List<CustomModel>>(emptyList())
        override val settings: Flow<AppSettings> = state
        override val promptHistory: Flow<List<PromptHistoryEntry>> = history
        override val chatPromptHistory: Flow<List<PromptHistoryEntry>> = chatHistory
        override val customModels: Flow<List<CustomModel>> = customModelsState

        override suspend fun updateTargetLanguage(language: String) {
            state.update { it.copy(targetLanguage = language) }
        }

        override suspend fun updateUserLanguage(language: String) {
            state.update { it.copy(userLanguage = language) }
        }

        override suspend fun updateCefrLevel(level: CefrLevel) {
            state.update { it.copy(cefrLevel = level) }
        }

        override suspend fun updateProviderId(providerId: String) {
            state.update { it.copy(providerId = providerId) }
        }

        override suspend fun updateModelName(modelName: String) {
            state.update { it.copy(modelName = modelName) }
        }

        override suspend fun updateStsReasoningEffort(effort: ReasoningEffort) {
            state.update { it.copy(stsReasoningEffort = effort) }
        }

        override suspend fun updateAdditionalSystemPrompt(prompt: String) {
            state.update { it.copy(additionalSystemPrompt = prompt) }
        }

        override suspend fun resetAdditionalSystemPrompt() {
            updateAdditionalSystemPrompt(AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT)
        }

        override suspend fun savePromptHistory(entries: List<PromptHistoryEntry>) {
            history.value = entries
        }

        override suspend fun updateIncludeVocabularyInSession(enabled: Boolean) {
            state.update { it.copy(includeVocabularyInSession = enabled) }
        }

        override suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean) {
            state.update { it.copy(useAdditionalSystemPrompt = enabled) }
        }

        override suspend fun updateSummarizationModelName(modelName: String) {
            state.update { it.copy(summarizationModelName = modelName) }
        }

        override suspend fun updateSummarizationReasoningEffort(effort: ReasoningEffort) {
            state.update { it.copy(summarizationReasoningEffort = effort) }
        }

        override suspend fun updateSummarizationSystemPrompt(prompt: String) {
            state.update { it.copy(summarizationSystemPrompt = prompt) }
        }

        override suspend fun resetSummarizationSystemPrompt() {
            updateSummarizationSystemPrompt(AppSettings.DEFAULT_SUMMARIZATION_SYSTEM_PROMPT)
        }

        override suspend fun updateChatSttProviderId(providerId: String) {
            state.update { it.copy(chatSttProviderId = providerId) }
        }

        override suspend fun updateChatSttModelName(modelName: String) {
            state.update { it.copy(chatSttModelName = modelName) }
        }

        override suspend fun updateChatTtsProviderId(providerId: String) {
            state.update { it.copy(chatTtsProviderId = providerId) }
        }

        override suspend fun updateChatTtsModelName(modelName: String) {
            state.update { it.copy(chatTtsModelName = modelName) }
        }

        override suspend fun updateChatTtsVoiceId(voiceId: String) {
            state.update { it.copy(chatTtsVoiceId = voiceId) }
        }

        override suspend fun updateChatAgentProviderId(providerId: String) {
            state.update { it.copy(chatAgentProviderId = providerId) }
        }

        override suspend fun updateChatAgentModelName(modelName: String) {
            state.update { it.copy(chatAgentModelName = modelName) }
        }

        override suspend fun updateChatAgentReasoningEffort(effort: ReasoningEffort) {
            state.update { it.copy(chatAgentReasoningEffort = effort) }
        }

        override suspend fun updateChatAutoPlayReplies(enabled: Boolean) {
            state.update { it.copy(chatAutoPlayReplies = enabled) }
        }

        override suspend fun updateChatContextMessageLimit(limit: Int?) {
            state.update { it.copy(chatContextMessageLimit = limit) }
        }

        override suspend fun updateChatIncludeVocabulary(enabled: Boolean) {
            state.update { it.copy(chatIncludeVocabulary = enabled) }
        }

        override suspend fun updateChatSaveSessionPermanently(enabled: Boolean) {
            state.update { it.copy(chatSaveSessionPermanently = enabled) }
        }

        override suspend fun updateChatAdditionalSystemPrompt(prompt: String) {
            state.update { it.copy(chatAdditionalSystemPrompt = prompt) }
        }

        override suspend fun resetChatAdditionalSystemPrompt() {
            updateChatAdditionalSystemPrompt(AppSettings.DEFAULT_CHAT_ADDITIONAL_SYSTEM_PROMPT)
        }

        override suspend fun saveChatPromptHistory(entries: List<PromptHistoryEntry>) {
            chatHistory.value = entries
        }

        override suspend fun saveCustomModels(models: List<CustomModel>) {
            customModelsState.value = models
        }
    }

    private class FakeSecureCredentialStore : SecureCredentialStore {
        private val keys = MutableStateFlow<Map<String, String>>(emptyMap())

        override suspend fun saveApiKey(providerId: String, apiKey: String) {
            keys.update { it + (providerId to apiKey) }
        }

        override suspend fun getApiKey(providerId: String): String? = keys.value[providerId]

        override suspend fun clearApiKey(providerId: String) {
            keys.update { it - providerId }
        }

        override suspend fun hasApiKey(providerId: String): Boolean = !keys.value[providerId].isNullOrBlank()

        override fun observeHasKey(providerId: String): Flow<Boolean> =
            keys.map { !it[providerId].isNullOrBlank() }
    }

    @Test
    fun settingsStateBecomesReadyWhenApiKeyIsSavedAndDropsWhenCleared() = runTest {
        val localDataSource = FakeSettingsLocalDataSource()
        val credentialStore = FakeSecureCredentialStore()
        val repository = SettingsRepositoryImpl(localDataSource, credentialStore)

        val initial = repository.settingsState.first()
        assertFalse(initial.hasApiKey)
        assertFalse(initial.isReadyForSession)

        repository.saveApiKey(AppSettings.DEFAULT_PROVIDER_ID, "secret-key-123")
        val afterSave = repository.settingsState.first()
        assertTrue(afterSave.hasApiKey)
        assertTrue(afterSave.isReadyForSession)

        repository.clearApiKey(AppSettings.DEFAULT_PROVIDER_ID)
        val afterClear = repository.settingsState.first()
        assertFalse(afterClear.hasApiKey)
        assertFalse(afterClear.isReadyForSession)
    }

    @Test
    fun switchingProviderIdReactsToProviderScopedApiKey() = runTest {
        val localDataSource = FakeSettingsLocalDataSource()
        val credentialStore = FakeSecureCredentialStore()
        val repository = SettingsRepositoryImpl(localDataSource, credentialStore)

        repository.saveApiKey("grok_voice", "grok-key")
        assertTrue(repository.settingsState.first().isReadyForSession)

        repository.updateProviderId("other_provider")
        val afterSwitch = repository.settingsState.first()
        assertEquals("other_provider", afterSwitch.settings.providerId)
        assertFalse(afterSwitch.hasApiKey)
        assertFalse(afterSwitch.isReadyForSession)

        repository.saveApiKey("other_provider", "other-key")
        assertTrue(repository.settingsState.first().isReadyForSession)
    }

    @Test
    fun updatingAdditionalSystemPromptNormalizesOnlyBlankText() = runTest {
        val repository = SettingsRepositoryImpl(FakeSettingsLocalDataSource(), FakeSecureCredentialStore())
        val customPrompt = "  First line\nSecond line  "

        repository.updateAdditionalSystemPrompt(customPrompt)
        assertEquals(customPrompt, repository.settingsState.first().settings.additionalSystemPrompt)

        repository.updateAdditionalSystemPrompt(" \n\t")
        assertEquals("", repository.settingsState.first().settings.additionalSystemPrompt)

        repository.resetAdditionalSystemPrompt()
        assertEquals(
            AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT,
            repository.settingsState.first().settings.additionalSystemPrompt,
        )
    }

    @Test
    fun updatingIncludeVocabularyInSessionPersistsThroughLocalDataSource() = runTest {
        val repository = SettingsRepositoryImpl(FakeSettingsLocalDataSource(), FakeSecureCredentialStore())

        assertTrue(repository.settingsState.first().settings.includeVocabularyInSession)

        repository.updateIncludeVocabularyInSession(false)
        assertFalse(repository.settingsState.first().settings.includeVocabularyInSession)

        repository.updateIncludeVocabularyInSession(true)
        assertTrue(repository.settingsState.first().settings.includeVocabularyInSession)
    }

    @Test
    fun reasoningEffortsDefaultToAutoAndUpdatesRoundTripIndependently() = runTest {
        val repository = SettingsRepositoryImpl(FakeSettingsLocalDataSource(), FakeSecureCredentialStore())

        val initial = repository.settingsState.first().settings
        assertEquals(ReasoningEffort.AUTO, initial.stsReasoningEffort)
        assertEquals(ReasoningEffort.AUTO, initial.summarizationReasoningEffort)
        assertEquals(ReasoningEffort.AUTO, initial.chatAgentReasoningEffort)
        assertEquals(ReasoningEffort.AUTO, AppSettings().stsReasoningEffort)
        assertEquals(ReasoningEffort.AUTO, AppSettings().summarizationReasoningEffort)
        assertEquals(ReasoningEffort.AUTO, AppSettings().chatAgentReasoningEffort)

        repository.updateStsReasoningEffort(ReasoningEffort.LOW)
        repository.updateSummarizationReasoningEffort(ReasoningEffort.MINIMAL)
        repository.updateChatAgentReasoningEffort(ReasoningEffort.MEDIUM)

        val updated = repository.settingsState.first().settings
        assertEquals(ReasoningEffort.LOW, updated.stsReasoningEffort)
        assertEquals(ReasoningEffort.MINIMAL, updated.summarizationReasoningEffort)
        assertEquals(ReasoningEffort.MEDIUM, updated.chatAgentReasoningEffort)

        repository.updateStsReasoningEffort(ReasoningEffort.AUTO)
        val afterReset = repository.settingsState.first().settings
        assertEquals(ReasoningEffort.AUTO, afterReset.stsReasoningEffort)
        assertEquals(ReasoningEffort.MINIMAL, afterReset.summarizationReasoningEffort)
        assertEquals(ReasoningEffort.MEDIUM, afterReset.chatAgentReasoningEffort)
    }

    @Test
    fun updatingUseAdditionalSystemPromptAndSummarizationModelPersistsAndIgnoresBlank() = runTest {
        val repository = SettingsRepositoryImpl(FakeSettingsLocalDataSource(), FakeSecureCredentialStore())

        assertTrue(repository.settingsState.first().settings.useAdditionalSystemPrompt)
        assertEquals(
            AppSettings.DEFAULT_SUMMARIZATION_MODEL_NAME,
            repository.settingsState.first().settings.summarizationModelName,
        )

        repository.updateUseAdditionalSystemPrompt(false)
        assertFalse(repository.settingsState.first().settings.useAdditionalSystemPrompt)

        repository.updateSummarizationModelName("   ")
        assertEquals(
            AppSettings.DEFAULT_SUMMARIZATION_MODEL_NAME,
            repository.settingsState.first().settings.summarizationModelName,
        )

        repository.updateSummarizationModelName("  grok-4.6  ")
        assertEquals("grok-4.6", repository.settingsState.first().settings.summarizationModelName)
    }

    @Test
    fun blankUpdatesAreIgnoredAndValidUpdatesPersist() = runTest {
        val localDataSource = FakeSettingsLocalDataSource()
        val credentialStore = FakeSecureCredentialStore()
        val repository = SettingsRepositoryImpl(localDataSource, credentialStore)

        repository.updateTargetLanguage("   ")
        repository.updateUserLanguage("")
        repository.updateModelName("   ")
        repository.updateCefrLevel(CefrLevel.C1)
        repository.updateTargetLanguage("ja")

        val state = repository.settingsState.first()
        assertEquals("ja", state.settings.targetLanguage)
        assertEquals(AppSettings.DEFAULT_USER_LANGUAGE, state.settings.userLanguage)
        assertEquals(AppSettings.DEFAULT_MODEL_NAME, state.settings.modelName)
        assertEquals(CefrLevel.C1, state.settings.cefrLevel)
    }

    @Test
    fun recordPromptHistoryOrdersMostRecentFirstDeduplicatesAndIgnoresBlankOrDefault() = runTest {
        var now = 1000L
        val repository = SettingsRepositoryImpl(
            localDataSource = FakeSettingsLocalDataSource(),
            credentialStore = FakeSecureCredentialStore(),
            nowEpochMs = { now },
        )

        repository.recordPromptHistory("   ")
        repository.recordPromptHistory("")
        repository.recordPromptHistory(AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT)
        assertEquals(emptyList(), repository.promptHistory.first())

        now = 2000L
        repository.recordPromptHistory("First prompt")
        now = 3000L
        repository.recordPromptHistory("Second prompt")

        assertEquals(
            listOf("Second prompt", "First prompt"),
            repository.promptHistory.first().map { it.text },
        )

        now = 4000L
        repository.recordPromptHistory("First prompt")

        val deduplicated = repository.promptHistory.first()
        assertEquals(listOf("First prompt", "Second prompt"), deduplicated.map { it.text })
        assertEquals(4000L, deduplicated.first().savedAtEpochMs)
    }

    @Test
    fun deletePromptHistoryEntryRemovesOnlyTargetEntry() = runTest {
        var now = 1000L
        val repository = SettingsRepositoryImpl(
            localDataSource = FakeSettingsLocalDataSource(),
            credentialStore = FakeSecureCredentialStore(),
            nowEpochMs = { now },
        )

        now = 1000L
        repository.recordPromptHistory("Prompt A")
        now = 2000L
        repository.recordPromptHistory("Prompt B")

        val initial = repository.promptHistory.first()
        val idToDelete = initial.first { it.text == "Prompt A" }.id

        repository.deletePromptHistoryEntry(idToDelete)

        assertEquals(
            listOf("Prompt B"),
            repository.promptHistory.first().map { it.text },
        )
    }

    @Test
    fun providerKeyStatusTracksAllRegisteredProvidersReactively() = runTest {
        val catalog = object : ProviderCatalog {
            override fun availableProviders(): List<ProviderOption> = listOf(
                ProviderOption(id = "grok_voice", displayName = "xAI"),
                ProviderOption(id = "openai_realtime", displayName = "OpenAI"),
            )

            override fun modelsForProvider(providerId: String): List<ProviderModelOption> = emptyList()
            override fun defaultModelNameForProvider(providerId: String): String? = null
            override fun summarizationModelsForProvider(providerId: String): List<ProviderModelOption> = emptyList()
            override fun defaultSummarizationModelNameForProvider(providerId: String): String? = null
            override fun defaultProviderId(): String = "grok_voice"
        }
        val localDataSource = FakeSettingsLocalDataSource()
        val credentialStore = FakeSecureCredentialStore()
        val repository = SettingsRepositoryImpl(
            localDataSource = localDataSource,
            credentialStore = credentialStore,
            providerCatalog = catalog,
        )

        val initial = repository.settingsState.first()
        assertEquals(
            mapOf("grok_voice" to false, "openai_realtime" to false, "openrouter" to false),
            initial.providerKeyStatus,
        )
        assertFalse(initial.hasApiKey)

        repository.saveApiKey("openai_realtime", "sk-openai")
        val afterOpenAiSave = repository.settingsState.first()
        assertEquals(
            mapOf("grok_voice" to false, "openai_realtime" to true, "openrouter" to false),
            afterOpenAiSave.providerKeyStatus,
        )
        // Active provider is still grok_voice
        assertFalse(afterOpenAiSave.hasApiKey)

        repository.updateProviderId("openai_realtime")
        val afterSwitch = repository.settingsState.first()
        assertTrue(afterSwitch.hasApiKey)
        assertTrue(afterSwitch.isReadyForSession)

        repository.clearApiKey("openai_realtime")
        val afterClear = repository.settingsState.first()
        assertEquals(
            mapOf("grok_voice" to false, "openai_realtime" to false, "openrouter" to false),
            afterClear.providerKeyStatus,
        )
        assertFalse(afterClear.hasApiKey)
        assertFalse(afterClear.isReadyForSession)
    }

    @Test
    fun chatSettingsAndOpenRouterKeyPersistIndependentlyOfLiveSettings() = runTest {
        var now = 1000L
        val repository = SettingsRepositoryImpl(
            localDataSource = FakeSettingsLocalDataSource(),
            credentialStore = FakeSecureCredentialStore(),
            nowEpochMs = { now },
        )

        repository.updateChatSttModelName("deepgram/nova-3")
        repository.updateChatTtsModelName("elevenlabs/eleven-v4-turbo")
        repository.updateChatTtsVoiceId("custom-voice-99")
        repository.updateChatAgentProviderId("openai_realtime")
        repository.updateChatAgentModelName("gpt-5.4-mini")
        repository.updateChatAutoPlayReplies(false)
        repository.updateChatContextMessageLimit(20)
        repository.updateChatIncludeVocabulary(false)
        repository.updateChatSaveSessionPermanently(true)
        repository.updateChatAdditionalSystemPrompt("Be concise.")
        repository.recordChatPromptHistory("Be concise.")

        repository.saveApiKey("openrouter", "or-key-123")
        repository.saveApiKey("openai_realtime", "oa-key-456")

        val state = repository.settingsState.first()
        assertTrue(state.isReadyForChat)
        assertFalse(state.isReadyForSession)
        assertEquals("deepgram/nova-3", state.settings.chatSttModelName)
        assertEquals("elevenlabs/eleven-v4-turbo", state.settings.chatTtsModelName)
        assertEquals("custom-voice-99", state.settings.chatTtsVoiceId)
        assertEquals("openai_realtime", state.settings.chatAgentProviderId)
        assertEquals("gpt-5.4-mini", state.settings.chatAgentModelName)
        assertFalse(state.settings.chatAutoPlayReplies)
        assertEquals(20, state.settings.chatContextMessageLimit)
        assertFalse(state.settings.chatIncludeVocabulary)
        assertTrue(state.settings.chatSaveSessionPermanently)
        assertEquals("Be concise.", state.settings.chatAdditionalSystemPrompt)
        assertEquals(listOf("Be concise."), repository.chatPromptHistory.first().map { it.text })
        assertTrue(repository.promptHistory.first().isEmpty())
    }

    @Test
    fun customModelsSaveUpdateAndDeleteScopedByProviderAndRole() = runTest {
        val repository = SettingsRepositoryImpl(
            localDataSource = FakeSettingsLocalDataSource(),
            credentialStore = FakeSecureCredentialStore(),
        )

        val voiceModel = CustomModel(
            id = "custom/voice-1",
            displayName = "Custom Voice",
            providerId = "openrouter",
            role = ModelRole.VOICE,
            pricing = ModelPricing(perMinuteUsd = 0.04),
        )
        val agentModel = CustomModel(
            id = "custom/agent-1",
            displayName = "Custom Agent",
            providerId = "openrouter",
            role = ModelRole.CHAT_AGENT,
            pricing = ModelPricing(inputUsdPer1M = 1.5, outputUsdPer1M = 4.5),
        )

        repository.saveCustomModel(voiceModel)
        repository.saveCustomModel(agentModel)
        assertEquals(2, repository.customModels.first().size)

        // Updating same (providerId, role, id) replaces previous entry
        repository.saveCustomModel(voiceModel.copy(displayName = "Custom Voice v2"))
        val updated = repository.customModels.first()
        assertEquals(2, updated.size)
        assertEquals("Custom Voice v2", updated.first { it.id == "custom/voice-1" }.displayName)

        // Deleting one leaves the other intact
        repository.deleteCustomModel(providerId = "openrouter", role = ModelRole.VOICE, modelId = "custom/voice-1")
        val remaining = repository.customModels.first()
        assertEquals(listOf("custom/agent-1"), remaining.map { it.id })
    }
}
