package de.franzsw.ststutor.settings.presentation

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.presentation.platform.ToastManager
import de.franzsw.ststutor.core.presentation.platform.ToastMessage
import de.franzsw.ststutor.core.presentation.platform.ToastType
import de.franzsw.ststutor.core.presentation.util.UiText
import de.franzsw.ststutor.core.usage.domain.CategoryModelUsage
import de.franzsw.ststutor.core.usage.domain.UsageCategory
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import de.franzsw.ststutor.core.usage.domain.UsageRepository
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.LanguagePresets
import de.franzsw.ststutor.settings.domain.CustomModel
import de.franzsw.ststutor.settings.domain.ModelRole
import de.franzsw.ststutor.settings.domain.PromptHistoryEntry
import de.franzsw.ststutor.settings.domain.ProviderCatalog
import de.franzsw.ststutor.settings.domain.ProviderModelOption
import de.franzsw.ststutor.settings.domain.ProviderOption
import de.franzsw.ststutor.settings.domain.SettingsRepository
import de.franzsw.ststutor.settings.domain.SettingsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private class FakeSettingsRepository(
        initial: AppSettings = AppSettings(),
    ) : SettingsRepository {
        private val appSettings = MutableStateFlow(initial)
        private val keys = MutableStateFlow<Map<String, String>>(emptyMap())
        private val history = MutableStateFlow<List<PromptHistoryEntry>>(emptyList())
        private val chatHistory = MutableStateFlow<List<PromptHistoryEntry>>(emptyList())
        private val customModelsFlow = MutableStateFlow<List<CustomModel>>(emptyList())

        override val settingsState: Flow<SettingsState> = combine(appSettings, keys) { settings, keyMap ->
            val allProviderIds = (
                keyMap.keys +
                    settings.providerId +
                    settings.chatSttProviderId +
                    settings.chatTtsProviderId +
                    settings.chatAgentProviderId +
                    setOf("grok_voice", "other_voice", "openrouter")
                )
                .filter { it.isNotBlank() }
                .distinct()
            val statusMap = allProviderIds.associateWith { id -> !keyMap[id].isNullOrBlank() }
            SettingsState(
                settings = settings,
                hasApiKey = !keyMap[settings.providerId].isNullOrBlank(),
                providerKeyStatus = statusMap,
            )
        }
        override val promptHistory: Flow<List<PromptHistoryEntry>> = history
        override val chatPromptHistory: Flow<List<PromptHistoryEntry>> = chatHistory
        override val customModels: Flow<List<CustomModel>> = customModelsFlow

        override suspend fun updateTargetLanguage(language: String) {
            appSettings.update { it.copy(targetLanguage = language) }
        }

        override suspend fun updateUserLanguage(language: String) {
            appSettings.update { it.copy(userLanguage = language) }
        }

        override suspend fun updateCefrLevel(level: CefrLevel) {
            appSettings.update { it.copy(cefrLevel = level) }
        }

        override suspend fun updateProviderId(providerId: String) {
            appSettings.update { it.copy(providerId = providerId) }
        }

        override suspend fun updateModelName(modelName: String) {
            appSettings.update { it.copy(modelName = modelName) }
        }

        override suspend fun updateStsReasoningEffort(effort: ReasoningEffort) {
            appSettings.update { it.copy(stsReasoningEffort = effort) }
        }

        override suspend fun updateAdditionalSystemPrompt(prompt: String) {
            appSettings.update { it.copy(additionalSystemPrompt = prompt.ifBlank { "" }) }
        }

        override suspend fun resetAdditionalSystemPrompt() {
            updateAdditionalSystemPrompt(AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT)
        }

        override suspend fun recordPromptHistory(text: String) {
            if (text.isBlank() || text == AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT) return
            val existing = history.value.firstOrNull { it.text == text }
            val entry = PromptHistoryEntry(
                id = existing?.id ?: "fake-${history.value.size + 1}",
                text = text,
                savedAtEpochMs = (history.value.maxOfOrNull { it.savedAtEpochMs } ?: 0L) + 1L,
            )
            history.update { listOf(entry) + it.filterNot { item -> item.text == text } }
        }

        override suspend fun deletePromptHistoryEntry(id: String) {
            history.update { it.filterNot { item -> item.id == id } }
        }

        override suspend fun updateIncludeVocabularyInSession(enabled: Boolean) {
            appSettings.update { it.copy(includeVocabularyInSession = enabled) }
        }

        override suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean) {
            appSettings.update { it.copy(useAdditionalSystemPrompt = enabled) }
        }

        override suspend fun updateSummarizationModelName(modelName: String) {
            appSettings.update { it.copy(summarizationModelName = modelName) }
        }

        override suspend fun updateSummarizationReasoningEffort(effort: ReasoningEffort) {
            appSettings.update { it.copy(summarizationReasoningEffort = effort) }
        }

        override suspend fun updateSummarizationSystemPrompt(prompt: String) {
            appSettings.update { it.copy(summarizationSystemPrompt = prompt.ifBlank { "" }) }
        }

        override suspend fun resetSummarizationSystemPrompt() {
            updateSummarizationSystemPrompt(AppSettings.DEFAULT_SUMMARIZATION_SYSTEM_PROMPT)
        }

        override suspend fun saveApiKey(providerId: String, apiKey: String) {
            keys.update { it + (providerId to apiKey) }
        }

        override suspend fun clearApiKey(providerId: String) {
            keys.update { it - providerId }
        }

        override suspend fun updateChatSttProviderId(providerId: String) {
            appSettings.update { it.copy(chatSttProviderId = providerId) }
        }

        override suspend fun updateChatSttModelName(modelName: String) {
            appSettings.update { it.copy(chatSttModelName = modelName) }
        }

        override suspend fun updateChatTtsProviderId(providerId: String) {
            appSettings.update { it.copy(chatTtsProviderId = providerId) }
        }

        override suspend fun updateChatTtsModelName(modelName: String) {
            appSettings.update { it.copy(chatTtsModelName = modelName) }
        }

        override suspend fun updateChatTtsVoiceId(voiceId: String) {
            appSettings.update { it.copy(chatTtsVoiceId = voiceId) }
        }

        override suspend fun updateChatAgentProviderId(providerId: String) {
            appSettings.update { it.copy(chatAgentProviderId = providerId) }
        }

        override suspend fun updateChatAgentModelName(modelName: String) {
            appSettings.update { it.copy(chatAgentModelName = modelName) }
        }

        override suspend fun updateChatAgentReasoningEffort(effort: ReasoningEffort) {
            appSettings.update { it.copy(chatAgentReasoningEffort = effort) }
        }

        override suspend fun updateChatAutoPlayReplies(enabled: Boolean) {
            appSettings.update { it.copy(chatAutoPlayReplies = enabled) }
        }

        override suspend fun updateChatContextMessageLimit(limit: Int?) {
            appSettings.update { it.copy(chatContextMessageLimit = limit?.takeIf { n -> n > 0 }) }
        }

        override suspend fun updateChatIncludeVocabulary(enabled: Boolean) {
            appSettings.update { it.copy(chatIncludeVocabulary = enabled) }
        }

        override suspend fun updateChatSaveSessionPermanently(enabled: Boolean) {
            appSettings.update { it.copy(chatSaveSessionPermanently = enabled) }
        }

        override suspend fun updateChatAdditionalSystemPrompt(prompt: String) {
            appSettings.update { it.copy(chatAdditionalSystemPrompt = prompt.ifBlank { "" }) }
        }

        override suspend fun resetChatAdditionalSystemPrompt() {
            updateChatAdditionalSystemPrompt(AppSettings.DEFAULT_CHAT_ADDITIONAL_SYSTEM_PROMPT)
        }

        override suspend fun recordChatPromptHistory(text: String) {
            if (text.isBlank() || text == AppSettings.DEFAULT_CHAT_ADDITIONAL_SYSTEM_PROMPT) return
            val existing = chatHistory.value.firstOrNull { it.text == text }
            val entry = PromptHistoryEntry(
                id = existing?.id ?: "fake-chat-${chatHistory.value.size + 1}",
                text = text,
                savedAtEpochMs = (chatHistory.value.maxOfOrNull { it.savedAtEpochMs } ?: 0L) + 1L,
            )
            chatHistory.update { listOf(entry) + it.filterNot { item -> item.text == text } }
        }

        override suspend fun deleteChatPromptHistoryEntry(id: String) {
            chatHistory.update { it.filterNot { item -> item.id == id } }
        }

        override suspend fun saveCustomModel(model: CustomModel) {
            customModelsFlow.update { current ->
                listOf(model) + current.filterNot {
                    it.providerId == model.providerId && it.role == model.role && it.id == model.id
                }
            }
        }

        override suspend fun deleteCustomModel(providerId: String, role: ModelRole, modelId: String) {
            customModelsFlow.update { current ->
                current.filterNot { it.providerId == providerId && it.role == role && it.id == modelId }
            }
        }

        fun storedKey(providerId: String): String? = keys.value[providerId]

        fun currentSettings(): AppSettings = appSettings.value
    }

    private class FakeProviderCatalog : ProviderCatalog {
        private val providers = listOf(
            ProviderOption(id = "grok_voice", displayName = "xAI"),
            ProviderOption(id = "other_voice", displayName = "Other Voice"),
        )

        private val grokVoiceEfforts = setOf(ReasoningEffort.NONE, ReasoningEffort.HIGH)
        private val grokTextEfforts = setOf(
            ReasoningEffort.LOW,
            ReasoningEffort.MEDIUM,
            ReasoningEffort.HIGH,
            ReasoningEffort.XHIGH,
        )

        private val modelsByProvider = mapOf(
            "grok_voice" to listOf(
                ProviderModelOption(
                    id = "grok-voice-3.0",
                    displayName = "Grok Voice 3.0",
                    supportedReasoningEfforts = grokVoiceEfforts,
                ),
                ProviderModelOption(
                    id = "grok-voice-latest",
                    displayName = "Grok Voice (Latest)",
                    supportedReasoningEfforts = grokVoiceEfforts,
                ),
            ),
            "other_voice" to listOf(
                ProviderModelOption(id = "other-voice-1.0", displayName = "Other Voice 1.0"),
                ProviderModelOption(
                    id = "other-voice-2.0",
                    displayName = "Other Voice 2.0",
                    supportedReasoningEfforts = setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM),
                ),
            ),
        )

        private val defaultsByProvider = mapOf(
            "grok_voice" to "grok-voice-3.0",
            "other_voice" to "other-voice-1.0",
        )

        override fun availableProviders(): List<ProviderOption> = providers

        override fun modelsForProvider(providerId: String): List<ProviderModelOption> =
            modelsByProvider[providerId].orEmpty()

        override fun defaultModelNameForProvider(providerId: String): String? =
            defaultsByProvider[providerId]

        private val summarizationModelsByProvider = mapOf(
            "grok_voice" to listOf(
                ProviderModelOption(
                    id = "grok-4.7",
                    displayName = "Grok 4.7",
                    supportedReasoningEfforts = grokTextEfforts,
                ),
                ProviderModelOption(
                    id = "grok-4.6",
                    displayName = "Grok 4.6",
                    supportedReasoningEfforts = grokTextEfforts,
                ),
                ProviderModelOption(
                    id = "grok-4.20-non-reasoning",
                    displayName = "Grok 4.20 Non-Reasoning",
                ),
            ),
            "other_voice" to listOf(
                ProviderModelOption(id = "other-summary-1", displayName = "Other Summary 1"),
                ProviderModelOption(
                    id = "other-summary-2",
                    displayName = "Other Summary 2",
                    supportedReasoningEfforts = setOf(ReasoningEffort.LOW),
                ),
            ),
        )

        private val defaultSummarizationByProvider = mapOf(
            "grok_voice" to "grok-4.7",
            "other_voice" to "other-summary-1",
        )

        override fun summarizationModelsForProvider(providerId: String): List<ProviderModelOption> =
            summarizationModelsByProvider[providerId].orEmpty()

        override fun defaultSummarizationModelNameForProvider(providerId: String): String? =
            defaultSummarizationByProvider[providerId]

        override fun defaultProviderId(): String? = providers.firstOrNull()?.id

        // Models only discoverable via search (not in any built-in list); used
        // to verify searched models remain selectable for their role.
        var extraSearchModels: List<ProviderModelOption> = emptyList()

        // Cache-resolved efforts by model id, simulating the OpenRouter
        // catalog cache for models absent from the built-in lists above.
        var cachedReasoningEffortsByModel: Map<String, Set<ReasoningEffort>> = emptyMap()

        override suspend fun supportedReasoningEfforts(
            providerId: String,
            modelId: String,
        ): Set<ReasoningEffort> = cachedReasoningEffortsByModel[modelId].orEmpty()

        override suspend fun searchModels(
            providerId: String,
            role: ModelRole,
            query: String,
        ): Result<List<ProviderModelOption>> {
            val merged = (localModelsFor(providerId, role) + extraSearchModels).distinctBy { it.id }
            val normalized = query.trim().lowercase()
            val filtered = if (normalized.isEmpty()) {
                merged
            } else {
                merged.filter {
                    it.id.lowercase().contains(normalized) ||
                        it.displayName.lowercase().contains(normalized)
                }
            }
            return Result.success(filtered)
        }

        override fun availableChatSttProviders(): List<ProviderOption> = listOf(
            ProviderOption(id = "openrouter", displayName = "OpenRouter"),
        )

        override fun chatSttModelsForProvider(providerId: String): List<ProviderModelOption> =
            if (providerId == "openrouter") {
                listOf(
                    ProviderModelOption(id = "elevenlabs/scribe-v3", displayName = "ElevenLabs Scribe v3"),
                    ProviderModelOption(id = "deepgram/nova-3", displayName = "Deepgram Nova-3"),
                )
            } else {
                emptyList()
            }

        override fun defaultChatSttModelNameForProvider(providerId: String): String? =
            chatSttModelsForProvider(providerId).firstOrNull()?.id

        override fun availableChatTtsProviders(): List<ProviderOption> = listOf(
            ProviderOption(id = "openrouter", displayName = "OpenRouter"),
        )

        override fun chatTtsModelsForProvider(providerId: String): List<ProviderModelOption> =
            if (providerId == "openrouter") {
                listOf(
                    ProviderModelOption(id = "elevenlabs/eleven-flash-v2.5", displayName = "ElevenLabs Flash v2.5"),
                    ProviderModelOption(id = "elevenlabs/eleven-v4-turbo", displayName = "ElevenLabs v4 Turbo"),
                )
            } else {
                emptyList()
            }

        override fun defaultChatTtsModelNameForProvider(providerId: String): String? =
            chatTtsModelsForProvider(providerId).firstOrNull()?.id
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialLoadPopulatesDefaultsAndNotReadyState() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(CefrLevel.B1, state.cefrLevel)
        assertEquals("grok_voice", state.providerId)
        assertEquals("grok-voice-3.0", state.modelName)
        assertTrue(state.availableProviders.map { it.id }.contains("grok_voice"))
        assertTrue(state.availableModels.map { it.id }.contains("grok-voice-3.0"))
        assertFalse(state.hasApiKey)
        assertFalse(state.isReadyForSession)
    }

    @Test
    fun additionalSystemPromptDraftIsPersistedOnlyOnSave() = runTest {
        val defaultPrompt = AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())
        val draft = "  Talk about travel.\nAsk one question.  "

        assertEquals(defaultPrompt, viewModel.uiState.value.additionalSystemPromptDraft)
        viewModel.onAction(SettingsAction.UpdateAdditionalSystemPromptDraft(draft))
        viewModel.onAction(SettingsAction.SelectCefrLevel(CefrLevel.C1))

        assertEquals(draft, viewModel.uiState.value.additionalSystemPromptDraft)
        assertEquals(defaultPrompt, repository.currentSettings().additionalSystemPrompt)

        viewModel.onAction(SettingsAction.SaveAdditionalSystemPrompt)

        assertEquals(draft, viewModel.uiState.value.additionalSystemPromptDraft)
        assertEquals(draft, repository.currentSettings().additionalSystemPrompt)
    }

    @Test
    fun clearResetAndBlankSaveCommitImmediatelyWithoutAffectingReadiness() = runTest {
        val repository = FakeSettingsRepository(AppSettings(additionalSystemPrompt = "Saved instructions"))
        repository.saveApiKey(AppSettings.DEFAULT_PROVIDER_ID, "test-key")
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        viewModel.onAction(SettingsAction.UpdateAdditionalSystemPromptDraft("Unsaved edit"))
        viewModel.onAction(SettingsAction.ClearAdditionalSystemPrompt)
        assertEquals("", viewModel.uiState.value.additionalSystemPromptDraft)
        assertEquals("", repository.currentSettings().additionalSystemPrompt)
        assertTrue(viewModel.uiState.value.isReadyForSession)

        viewModel.onAction(SettingsAction.ResetAdditionalSystemPrompt)
        val defaultPrompt = AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT
        assertEquals(defaultPrompt, viewModel.uiState.value.additionalSystemPromptDraft)
        assertEquals(defaultPrompt, repository.currentSettings().additionalSystemPrompt)

        viewModel.onAction(SettingsAction.UpdateAdditionalSystemPromptDraft(" \n\t"))
        viewModel.onAction(SettingsAction.SaveAdditionalSystemPrompt)
        assertEquals("", viewModel.uiState.value.additionalSystemPromptDraft)
        assertEquals("", repository.currentSettings().additionalSystemPrompt)
        assertTrue(viewModel.uiState.value.isReadyForSession)
    }

    @Test
    fun summarizationPromptDraftIsPersistedOnlyOnSaveAndResetRestoresDefault() = runTest {
        val defaultPrompt = AppSettings.DEFAULT_SUMMARIZATION_SYSTEM_PROMPT
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())
        val draft = "Focus on vocabulary learned. Keep it very short."

        assertEquals(defaultPrompt, viewModel.uiState.value.summarizationSystemPromptDraft)
        viewModel.onAction(SettingsAction.UpdateSummarizationSystemPromptDraft(draft))
        viewModel.onAction(SettingsAction.SelectCefrLevel(CefrLevel.C1))

        assertEquals(draft, viewModel.uiState.value.summarizationSystemPromptDraft)
        assertEquals(defaultPrompt, repository.currentSettings().summarizationSystemPrompt)

        viewModel.onAction(SettingsAction.SaveSummarizationSystemPrompt)
        assertEquals(draft, viewModel.uiState.value.summarizationSystemPromptDraft)
        assertEquals(draft, repository.currentSettings().summarizationSystemPrompt)

        viewModel.onAction(SettingsAction.ResetSummarizationSystemPrompt)
        assertEquals(defaultPrompt, viewModel.uiState.value.summarizationSystemPromptDraft)
        assertEquals(defaultPrompt, repository.currentSettings().summarizationSystemPrompt)

        viewModel.onAction(SettingsAction.ClearSummarizationSystemPrompt)
        assertEquals("", viewModel.uiState.value.summarizationSystemPromptDraft)
        assertEquals("", repository.currentSettings().summarizationSystemPrompt)
    }

    @Test
    fun presetAndCustomLanguageUpdatesPersistAndReflectInUiState() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        val german = LanguagePresets.all.first { it.code == "de" }
        viewModel.onAction(SettingsAction.SelectTargetLanguagePreset(german))
        assertEquals("de", viewModel.uiState.value.targetLanguage)
        assertFalse(viewModel.uiState.value.isCustomTargetLanguageSelected)

        viewModel.onAction(SettingsAction.SelectCustomTargetLanguage)
        assertTrue(viewModel.uiState.value.isCustomTargetLanguageSelected)

        viewModel.onAction(SettingsAction.UpdateTargetLanguageDraft("pt-BR"))
        viewModel.onAction(SettingsAction.SaveCustomTargetLanguage)
        assertEquals("pt-BR", viewModel.uiState.value.targetLanguage)
        assertTrue(viewModel.uiState.value.isCustomTargetLanguageSelected)
        assertNull(viewModel.uiState.value.validationError)
    }

    @Test
    fun blankFieldsShowValidationErrorAndRetainPreviousValues() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        viewModel.onAction(SettingsAction.UpdateTargetLanguageDraft("   "))
        viewModel.onAction(SettingsAction.SaveCustomTargetLanguage)
        assertNotNull(viewModel.uiState.value.validationError)
        assertEquals(AppSettings.DEFAULT_TARGET_LANGUAGE, viewModel.uiState.value.targetLanguage)

        viewModel.onAction(SettingsAction.SelectModel("   "))
        assertNotNull(viewModel.uiState.value.validationError)
        assertEquals(AppSettings.DEFAULT_MODEL_NAME, viewModel.uiState.value.modelName)

        viewModel.onAction(SettingsAction.SelectModel("grok-voice-latest"))
        assertEquals("grok-voice-latest", viewModel.uiState.value.modelName)
        assertEquals("grok-voice-latest", repository.currentSettings().modelName)

        viewModel.onAction(SettingsAction.SelectProvider("   "))
        assertNotNull(viewModel.uiState.value.validationError)
        assertEquals(AppSettings.DEFAULT_PROVIDER_ID, viewModel.uiState.value.providerId)

        viewModel.onAction(SettingsAction.SelectProvider("unknown_provider"))
        assertNotNull(viewModel.uiState.value.validationError)
        assertEquals(AppSettings.DEFAULT_PROVIDER_ID, viewModel.uiState.value.providerId)

        viewModel.onAction(SettingsAction.UpdateApiKeyDraft("   "))
        viewModel.onAction(SettingsAction.SaveApiKey)
        assertNotNull(viewModel.uiState.value.validationError)
        assertFalse(viewModel.uiState.value.hasApiKey)
    }

    @Test
    fun savingAndClearingApiKeyUpdatesReadinessAndConfirmationState() = runTest {
        val repository = FakeSettingsRepository()
        val toastManager = ToastManager()
        val toasts = mutableListOf<ToastMessage>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            toastManager.messages.toList(toasts)
        }
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog(), toastManager = toastManager)

        viewModel.onAction(SettingsAction.UpdateApiKeyDraft("xai-test-key-123"))
        viewModel.onAction(SettingsAction.SaveApiKey)

        val afterSave = viewModel.uiState.value
        assertEquals("", afterSave.apiKeyDraft)
        assertFalse(afterSave.isApiKeyVisible)
        assertTrue(afterSave.hasApiKey)
        assertTrue(afterSave.isReadyForSession)
        assertEquals(UiText.DynamicString("API key saved securely."), toasts.lastOrNull()?.text)
        assertEquals(ToastType.Success, toasts.lastOrNull()?.type)
        assertEquals("xai-test-key-123", repository.storedKey("grok_voice"))

        viewModel.onAction(SettingsAction.RequestClearApiKey)
        assertTrue(viewModel.uiState.value.showClearApiKeyDialog)

        viewModel.onAction(SettingsAction.ConfirmClearApiKey)
        val afterClear = viewModel.uiState.value
        assertFalse(afterClear.showClearApiKeyDialog)
        assertFalse(afterClear.hasApiKey)
        assertFalse(afterClear.isReadyForSession)
        assertEquals(UiText.DynamicString("API key cleared."), toasts.lastOrNull()?.text)
        assertEquals(ToastType.Success, toasts.lastOrNull()?.type)
        assertNull(repository.storedKey("grok_voice"))
        collectJob.cancel()
    }

    @Test
    fun selectingProviderAndModelPersistsAndReflectsInUiState() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        viewModel.onAction(SettingsAction.SelectModel("grok-voice-latest"))
        assertEquals("grok-voice-latest", viewModel.uiState.value.modelName)
        assertEquals("grok-voice-latest", repository.currentSettings().modelName)
        assertNull(viewModel.uiState.value.validationError)

        // Re-selecting same provider keeps its grok-specific model
        viewModel.onAction(SettingsAction.SelectProvider("grok_voice"))
        assertEquals("grok_voice", viewModel.uiState.value.providerId)
        assertEquals("grok-voice-latest", viewModel.uiState.value.modelName)
        assertEquals(
            listOf("grok-voice-3.0", "grok-voice-latest"),
            viewModel.uiState.value.availableModels.map { it.id },
        )
    }

    @Test
    fun selectingProviderWithUnsupportedModelResetsToProviderDefault() = runTest {
        val repository = FakeSettingsRepository()
        val toastManager = ToastManager()
        val toasts = mutableListOf<ToastMessage>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            toastManager.messages.toList(toasts)
        }
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog(), toastManager = toastManager)

        viewModel.onAction(SettingsAction.SelectModel("grok-voice-latest"))
        assertEquals("grok-voice-latest", viewModel.uiState.value.modelName)

        viewModel.onAction(SettingsAction.SelectProvider("other_voice"))
        val state = viewModel.uiState.value
        assertEquals("other_voice", state.providerId)
        assertEquals("other-voice-1.0", state.modelName)
        assertEquals(
            listOf("other-voice-1.0", "other-voice-2.0"),
            state.availableModels.map { it.id },
        )
        assertEquals("other_voice", repository.currentSettings().providerId)
        assertEquals("other-voice-1.0", repository.currentSettings().modelName)
        assertEquals(ToastType.Info, toasts.lastOrNull()?.type)
        assertTrue((toasts.lastOrNull()?.text as? UiText.DynamicString)?.value.orEmpty().contains("Model reset"))
        collectJob.cancel()
    }

    @Test
    fun selectingProviderResetsUnsupportedModelInReverseDirection() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        // other-voice-2.0 is supported by other_voice; move there and select it
        viewModel.onAction(SettingsAction.SelectProvider("other_voice"))
        viewModel.onAction(SettingsAction.SelectModel("other-voice-2.0"))
        assertEquals("other-voice-2.0", viewModel.uiState.value.modelName)

        // Switching back to grok resets because other-voice-2.0 is unsupported there
        viewModel.onAction(SettingsAction.SelectProvider("grok_voice"))
        assertEquals("grok_voice", viewModel.uiState.value.providerId)
        assertEquals("grok-voice-3.0", viewModel.uiState.value.modelName)
    }

    @Test
    fun unknownLegacyProviderAndModelFallBackToDefaultWithStatusFeedback() = runTest {
        val repository = FakeSettingsRepository(
            initial = AppSettings(
                providerId = "legacy_unknown_provider",
                modelName = "grok-voice-4.0",
            ),
        )
        val toastManager = ToastManager()
        val toasts = mutableListOf<ToastMessage>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            toastManager.messages.toList(toasts)
        }
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog(), toastManager = toastManager)

        val state = viewModel.uiState.value
        assertEquals("grok_voice", state.providerId)
        assertEquals("grok-voice-3.0", state.modelName)
        assertTrue(state.availableProviders.isNotEmpty())
        assertEquals(
            listOf("grok-voice-3.0", "grok-voice-latest"),
            state.availableModels.map { it.id },
        )
        assertEquals(ToastType.Info, toasts.lastOrNull()?.type)
        assertTrue((toasts.lastOrNull()?.text as? UiText.DynamicString)?.value.orEmpty().contains("no longer available"))
        collectJob.cancel()
    }

    @Test
    fun persistedUnsupportedVoiceModelResetsToProviderDefaultOnLoad() = runTest {
        // A text LLM persisted as the voice model (possible before role
        // filtering existed) is not in the provider's realtime allowlist.
        val repository = FakeSettingsRepository(
            initial = AppSettings(
                providerId = "grok_voice",
                modelName = "grok-4.7",
            ),
        )
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        val state = viewModel.uiState.value
        assertEquals("grok_voice", state.providerId)
        assertEquals("grok-voice-3.0", state.modelName)
    }

    @Test
    fun customVoiceModelWithKnownProviderIsPreservedOnLoad() = runTest {
        val repository = FakeSettingsRepository(
            initial = AppSettings(
                providerId = "grok_voice",
                modelName = "custom/voice-beta",
            ),
        )
        repository.saveCustomModel(
            CustomModel(
                id = "custom/voice-beta",
                displayName = "Custom Voice Beta",
                providerId = "grok_voice",
                role = ModelRole.VOICE,
            ),
        )
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        val state = viewModel.uiState.value
        assertEquals("grok_voice", state.providerId)
        assertEquals("custom/voice-beta", state.modelName)
    }

    @Test
    fun unsupportedModelSelectionsAreRejectedForEveryRole() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        // A text LLM is not a voice model.
        viewModel.onAction(SettingsAction.SelectModel("grok-4.7"))
        var state = viewModel.uiState.value
        assertNotNull(state.validationError)
        assertTrue(state.validationError.orEmpty().contains("not a supported voice model"))
        assertEquals(AppSettings.DEFAULT_MODEL_NAME, state.modelName)
        assertEquals(AppSettings.DEFAULT_MODEL_NAME, repository.currentSettings().modelName)

        // A text LLM is not a Chat STT or Chat TTS model.
        viewModel.onAction(SettingsAction.SelectChatSttModel("grok-4.7"))
        state = viewModel.uiState.value
        assertNotNull(state.validationError)
        assertTrue(state.validationError.orEmpty().contains("not a supported Chat STT model"))
        assertEquals(AppSettings.DEFAULT_CHAT_STT_MODEL_NAME, state.chatSttModelName)
        assertEquals(AppSettings.DEFAULT_CHAT_STT_MODEL_NAME, repository.currentSettings().chatSttModelName)

        viewModel.onAction(SettingsAction.SelectChatTtsModel("grok-4.7"))
        state = viewModel.uiState.value
        assertNotNull(state.validationError)
        assertTrue(state.validationError.orEmpty().contains("not a supported Chat TTS model"))
        assertEquals(AppSettings.DEFAULT_CHAT_TTS_MODEL_NAME, state.chatTtsModelName)
        assertEquals(AppSettings.DEFAULT_CHAT_TTS_MODEL_NAME, repository.currentSettings().chatTtsModelName)

        // A voice model is not a summarization or chat-agent model.
        viewModel.onAction(SettingsAction.SelectSummarizationModel("grok-voice-3.0"))
        state = viewModel.uiState.value
        assertNotNull(state.validationError)
        assertTrue(state.validationError.orEmpty().contains("not a supported summarization model"))
        assertEquals(AppSettings.DEFAULT_SUMMARIZATION_MODEL_NAME, state.summarizationModelName)
        assertEquals(
            AppSettings.DEFAULT_SUMMARIZATION_MODEL_NAME,
            repository.currentSettings().summarizationModelName,
        )

        viewModel.onAction(SettingsAction.SelectChatAgentModel("elevenlabs/scribe-v3"))
        state = viewModel.uiState.value
        assertNotNull(state.validationError)
        assertTrue(state.validationError.orEmpty().contains("not a supported Chat Agent model"))
        assertEquals(AppSettings.DEFAULT_CHAT_AGENT_MODEL_NAME, state.chatAgentModelName)
        assertEquals(AppSettings.DEFAULT_CHAT_AGENT_MODEL_NAME, repository.currentSettings().chatAgentModelName)
    }

    @Test
    fun searchedAndCustomModelsRemainSelectableForTheirRole() = runTest {
        val repository = FakeSettingsRepository()
        val catalog = FakeProviderCatalog().apply {
            extraSearchModels = listOf(
                ProviderModelOption(id = "searched/text-1", displayName = "Searched Text 1"),
            )
        }
        val viewModel = SettingsViewModel(repository, catalog)

        // A searched text model appears in the picker results and can be
        // selected for summarization (remote discovery is legitimate there).
        viewModel.onAction(SettingsAction.OpenSummarizationModelPicker)
        assertTrue(viewModel.uiState.value.modelSearchResults.any { it.id == "searched/text-1" })
        viewModel.onAction(SettingsAction.SelectSummarizationModel("searched/text-1"))
        assertEquals("searched/text-1", viewModel.uiState.value.summarizationModelName)
        assertEquals("searched/text-1", repository.currentSettings().summarizationModelName)
        assertNull(viewModel.uiState.value.validationError)

        // A custom model for the role/provider can likewise be selected.
        repository.saveCustomModel(
            CustomModel(
                id = "custom/voice-gamma",
                displayName = "Custom Voice Gamma",
                providerId = "grok_voice",
                role = ModelRole.VOICE,
            ),
        )
        viewModel.onAction(SettingsAction.SelectModel("custom/voice-gamma"))
        assertEquals("custom/voice-gamma", viewModel.uiState.value.modelName)
        assertEquals("custom/voice-gamma", repository.currentSettings().modelName)
        assertNull(viewModel.uiState.value.validationError)
    }

    @Test
    fun searchAndCustomModelCreationAndDeletionWorkEndToEnd() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        viewModel.onAction(SettingsAction.OpenModelPicker)
        viewModel.onAction(SettingsAction.UpdateModelSearchQuery(ModelRole.VOICE, "latest"))
        assertEquals(listOf("grok-voice-latest"), viewModel.uiState.value.modelSearchResults.map { it.id })

        viewModel.onAction(SettingsAction.OpenAddCustomModelDialog(ModelRole.VOICE))
        viewModel.onAction(SettingsAction.UpdateCustomModelIdDraft("custom/voice-beta"))
        viewModel.onAction(SettingsAction.UpdateCustomModelNameDraft("Custom Voice Beta"))
        viewModel.onAction(SettingsAction.UpdateCustomModelPerMinuteRateDraft("0.04"))
        viewModel.onAction(SettingsAction.SaveCustomModel)

        val afterSave = viewModel.uiState.value
        assertEquals("custom/voice-beta", afterSave.modelName)
        assertEquals(1, afterSave.customModels.size)
        assertTrue(afterSave.availableModels.any { it.id == "custom/voice-beta" && it.isCustom })

        viewModel.onAction(SettingsAction.DeleteCustomModel("grok_voice", ModelRole.VOICE, "custom/voice-beta"))
        assertEquals(0, viewModel.uiState.value.customModels.size)
    }

    @Test
    fun usageByModelIsObservedAndExposedInUiState() = runTest {
        val repository = FakeSettingsRepository()
        val usageFlow = MutableStateFlow(
            listOf(
                CategoryModelUsage(
                    category = UsageCategory.STS,
                    modelName = "grok-voice-3.0",
                    daily = UsageMetrics(seconds = 60L),
                    monthly = UsageMetrics(seconds = 300L),
                    total = UsageMetrics(seconds = 900L),
                ),
            ),
        )
        val usageRepository = object : UsageRepository {
            override fun observeUsage(): Flow<List<CategoryModelUsage>> = usageFlow
            override suspend fun recordUsage(category: UsageCategory, modelName: String, metrics: UsageMetrics) = Unit
        }
        val viewModel = SettingsViewModel(
            settingsRepository = repository,
            providerCatalog = FakeProviderCatalog(),
            usageRepository = usageRepository,
        )

        assertEquals(1, viewModel.uiState.value.usageByModel.size)
        assertEquals(60L, viewModel.uiState.value.usageByModel.single().daily.seconds)
        assertEquals(300L, viewModel.uiState.value.usageByModel.single().monthly.seconds)
        assertEquals(900L, viewModel.uiState.value.usageByModel.single().total.seconds)

        // Verify three-card stats projection including combined LLM row
        usageFlow.value = listOf(
            CategoryModelUsage(
                category = UsageCategory.STS,
                modelName = "grok-voice-3.0",
                daily = UsageMetrics(seconds = 60L, costUsd = 0.05),
                monthly = UsageMetrics(seconds = 300L, costUsd = 0.25),
                total = UsageMetrics(seconds = 900L, costUsd = 0.75),
            ),
            CategoryModelUsage(
                category = UsageCategory.SUMMARIZATION,
                modelName = "grok-4.7",
                daily = UsageMetrics(inputTokens = 400L, outputTokens = 100L, costUsd = 0.002),
                monthly = UsageMetrics(inputTokens = 400L, outputTokens = 100L, costUsd = 0.002),
                total = UsageMetrics(inputTokens = 400L, outputTokens = 100L, costUsd = 0.002),
            ),
            CategoryModelUsage(
                category = UsageCategory.CHAT_AGENT,
                modelName = "grok-4.7",
                daily = UsageMetrics(inputTokens = 200L, outputTokens = 50L, costUsd = 0.001),
                monthly = UsageMetrics(inputTokens = 200L, outputTokens = 50L, costUsd = 0.001),
                total = UsageMetrics(inputTokens = 200L, outputTokens = 50L, costUsd = 0.001),
            ),
            CategoryModelUsage(
                category = UsageCategory.TTS,
                modelName = "elevenlabs/eleven-flash-v2.5",
                daily = UsageMetrics(characters = 1000L, costUsd = 0.015),
                monthly = UsageMetrics(characters = 1000L, costUsd = 0.015),
                total = UsageMetrics(characters = 1000L, costUsd = 0.015),
            ),
        )
        val projection = viewModel.uiState.value.statsProjection
        assertEquals(1, projection.liveStsRows.size)
        assertEquals(1, projection.liveSummarizationRows.size)
        assertEquals(1, projection.chatAgentRows.size)
        assertEquals(1, projection.chatTtsRows.size)
        assertEquals("1,000 chars", projection.chatTtsRows.single().today.primaryUnits)
        assertEquals("$0.02", projection.chatTtsRows.single().today.costUsd)
        assertEquals("750 tok", projection.totalLlmRow?.today?.primaryUnits)
        assertEquals("$0.0030", projection.totalLlmRow?.today?.costUsd)
    }

    @Test
    fun savingCustomPromptRecordsHistoryWhileBlankClearAndResetDoNot() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        // Saving default prompt does not record
        viewModel.onAction(SettingsAction.SaveAdditionalSystemPrompt)
        assertEquals(emptyList(), viewModel.uiState.value.promptHistory)

        // Blank save does not record
        viewModel.onAction(SettingsAction.UpdateAdditionalSystemPromptDraft("   "))
        viewModel.onAction(SettingsAction.SaveAdditionalSystemPrompt)
        assertEquals(emptyList(), viewModel.uiState.value.promptHistory)

        // Saving custom prompt records it
        viewModel.onAction(SettingsAction.UpdateAdditionalSystemPromptDraft("Focus on past tense"))
        viewModel.onAction(SettingsAction.SaveAdditionalSystemPrompt)
        assertEquals(listOf("Focus on past tense"), viewModel.uiState.value.promptHistory.map { it.text })

        // Clear and Reset do not add entries
        viewModel.onAction(SettingsAction.ClearAdditionalSystemPrompt)
        viewModel.onAction(SettingsAction.ResetAdditionalSystemPrompt)
        assertEquals(listOf("Focus on past tense"), viewModel.uiState.value.promptHistory.map { it.text })

        // Saving another custom prompt puts it first, and re-saving moves existing to top without duplication
        viewModel.onAction(SettingsAction.UpdateAdditionalSystemPromptDraft("Use short sentences"))
        viewModel.onAction(SettingsAction.SaveAdditionalSystemPrompt)
        assertEquals(
            listOf("Use short sentences", "Focus on past tense"),
            viewModel.uiState.value.promptHistory.map { it.text },
        )

        viewModel.onAction(SettingsAction.UpdateAdditionalSystemPromptDraft("Focus on past tense"))
        viewModel.onAction(SettingsAction.SaveAdditionalSystemPrompt)
        assertEquals(
            listOf("Focus on past tense", "Use short sentences"),
            viewModel.uiState.value.promptHistory.map { it.text },
        )
    }

    @Test
    fun selectingHistoryEntryAppliesImmediatelyAndDeletingPreservesActivePrompt() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        viewModel.onAction(SettingsAction.UpdateAdditionalSystemPromptDraft("First custom prompt"))
        viewModel.onAction(SettingsAction.SaveAdditionalSystemPrompt)
        viewModel.onAction(SettingsAction.UpdateAdditionalSystemPromptDraft("Second custom prompt"))
        viewModel.onAction(SettingsAction.SaveAdditionalSystemPrompt)

        val firstEntry = viewModel.uiState.value.promptHistory.first { it.text == "First custom prompt" }

        // Select first entry -> updates active prompt & editor draft without reordering history
        viewModel.onAction(SettingsAction.SelectPromptHistoryEntry(firstEntry.id))
        assertEquals("First custom prompt", viewModel.uiState.value.additionalSystemPrompt)
        assertEquals("First custom prompt", viewModel.uiState.value.additionalSystemPromptDraft)
        assertEquals("First custom prompt", repository.currentSettings().additionalSystemPrompt)
        assertEquals(
            listOf("Second custom prompt", "First custom prompt"),
            viewModel.uiState.value.promptHistory.map { it.text },
        )

        // Delete the currently active entry -> removes from history, active prompt and editor stay unchanged
        viewModel.onAction(SettingsAction.DeletePromptHistoryEntry(firstEntry.id))
        assertEquals(listOf("Second custom prompt"), viewModel.uiState.value.promptHistory.map { it.text })
        assertEquals("First custom prompt", viewModel.uiState.value.additionalSystemPrompt)
        assertEquals("First custom prompt", viewModel.uiState.value.additionalSystemPromptDraft)
        assertEquals("First custom prompt", repository.currentSettings().additionalSystemPrompt)
    }

    @Test
    fun pickerActionsOpenDismissAndCloseOnSelection() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        assertFalse(viewModel.uiState.value.showProviderPicker)
        assertFalse(viewModel.uiState.value.showModelPicker)

        viewModel.onAction(SettingsAction.OpenProviderPicker)
        assertTrue(viewModel.uiState.value.showProviderPicker)

        viewModel.onAction(SettingsAction.DismissProviderPicker)
        assertFalse(viewModel.uiState.value.showProviderPicker)

        viewModel.onAction(SettingsAction.OpenProviderPicker)
        viewModel.onAction(SettingsAction.SelectProvider("other_voice"))
        assertFalse(viewModel.uiState.value.showProviderPicker)
        assertEquals("other_voice", viewModel.uiState.value.providerId)

        viewModel.onAction(SettingsAction.OpenModelPicker)
        assertTrue(viewModel.uiState.value.showModelPicker)

        viewModel.onAction(SettingsAction.DismissModelPicker)
        assertFalse(viewModel.uiState.value.showModelPicker)

        viewModel.onAction(SettingsAction.OpenModelPicker)
        viewModel.onAction(SettingsAction.SelectModel("other-voice-2.0"))
        assertFalse(viewModel.uiState.value.showModelPicker)
        assertEquals("other-voice-2.0", viewModel.uiState.value.modelName)

        viewModel.onAction(SettingsAction.OpenSummarizationModelPicker)
        assertTrue(viewModel.uiState.value.showSummarizationModelPicker)

        viewModel.onAction(SettingsAction.DismissSummarizationModelPicker)
        assertFalse(viewModel.uiState.value.showSummarizationModelPicker)

        viewModel.onAction(SettingsAction.OpenSummarizationModelPicker)
        viewModel.onAction(SettingsAction.SelectSummarizationModel("other-summary-2"))
        assertFalse(viewModel.uiState.value.showSummarizationModelPicker)
        assertEquals("other-summary-2", viewModel.uiState.value.summarizationModelName)
        assertEquals("other-summary-2", repository.currentSettings().summarizationModelName)
    }

    @Test
    fun switchingProviderResetsUnsupportedSummarizationModelToNewProviderDefault() = runTest {
        val repository = FakeSettingsRepository(
            AppSettings(providerId = "grok_voice", summarizationModelName = "grok-4.6"),
        )
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        assertEquals("grok-4.6", viewModel.uiState.value.summarizationModelName)

        viewModel.onAction(SettingsAction.SelectProvider("other_voice"))

        assertEquals("other_voice", viewModel.uiState.value.providerId)
        assertEquals("other-summary-1", viewModel.uiState.value.summarizationModelName)
        assertEquals("other-summary-1", repository.currentSettings().summarizationModelName)
    }

    @Test
    fun switchingProviderClearsApiKeyDraftResetsVisibilityAndExposesProviderKeyStatus() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        repository.saveApiKey("grok_voice", "grok-secret")
        assertEquals(true, viewModel.uiState.value.providerKeyStatus["grok_voice"])
        assertEquals(false, viewModel.uiState.value.providerKeyStatus["other_voice"])
        assertTrue(viewModel.uiState.value.hasApiKey)

        viewModel.onAction(SettingsAction.UpdateApiKeyDraft("unsaved-draft"))
        viewModel.onAction(SettingsAction.ToggleApiKeyVisibility)
        assertEquals("unsaved-draft", viewModel.uiState.value.apiKeyDraft)
        assertTrue(viewModel.uiState.value.isApiKeyVisible)

        // Switching to a different provider clears draft and resets visibility
        viewModel.onAction(SettingsAction.SelectProvider("other_voice"))
        val afterSwitch = viewModel.uiState.value
        assertEquals("", afterSwitch.apiKeyDraft)
        assertFalse(afterSwitch.isApiKeyVisible)
        assertFalse(afterSwitch.hasApiKey)
        assertEquals(true, afterSwitch.providerKeyStatus["grok_voice"])
        assertEquals(false, afterSwitch.providerKeyStatus["other_voice"])
    }

    @Test
    fun chatSetupActionsAndReadinessAreIndependentOfLiveTutor() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        assertFalse(viewModel.uiState.value.isReadyForChat)
        assertFalse(viewModel.uiState.value.isReadyForSession)

        viewModel.onAction(SettingsAction.OpenChatSttModelPicker)
        assertTrue(viewModel.uiState.value.showChatSttModelPicker)
        viewModel.onAction(SettingsAction.SelectChatSttModel("deepgram/nova-3"))
        assertFalse(viewModel.uiState.value.showChatSttModelPicker)
        assertEquals("deepgram/nova-3", viewModel.uiState.value.chatSttModelName)

        viewModel.onAction(SettingsAction.SelectChatTtsModel("elevenlabs/eleven-v4-turbo"))
        assertEquals("elevenlabs/eleven-v4-turbo", viewModel.uiState.value.chatTtsModelName)

        viewModel.onAction(SettingsAction.UpdateChatTtsVoiceIdDraft("  custom-voice-1  "))
        viewModel.onAction(SettingsAction.SaveChatTtsVoiceId)
        assertEquals("custom-voice-1", viewModel.uiState.value.chatTtsVoiceId)

        viewModel.onAction(SettingsAction.ToggleChatAutoPlayReplies(false))
        assertFalse(viewModel.uiState.value.chatAutoPlayReplies)

        assertEquals(null, viewModel.uiState.value.chatContextMessageLimit)
        viewModel.onAction(SettingsAction.OpenChatContextMessageLimitPicker)
        assertTrue(viewModel.uiState.value.showChatContextMessageLimitPicker)
        viewModel.onAction(SettingsAction.SelectChatContextMessageLimit(10))
        assertFalse(viewModel.uiState.value.showChatContextMessageLimitPicker)
        assertEquals(10, viewModel.uiState.value.chatContextMessageLimit)
        viewModel.onAction(SettingsAction.SelectChatContextMessageLimit(null))
        assertEquals(null, viewModel.uiState.value.chatContextMessageLimit)

        // Switch Chat Agent provider -> resets agent model to new provider's default
        viewModel.onAction(SettingsAction.SelectChatAgentProvider("other_voice"))
        assertEquals("other_voice", viewModel.uiState.value.chatAgentProviderId)
        assertEquals("other-summary-1", viewModel.uiState.value.chatAgentModelName)

        // Configure OpenRouter + Chat Agent API keys -> Chat ready while Live Tutor (grok_voice) is not ready
        viewModel.onAction(SettingsAction.UpdateOpenRouterApiKeyDraft("or-secret"))
        viewModel.onAction(SettingsAction.SaveOpenRouterApiKey)
        assertTrue(viewModel.uiState.value.hasOpenRouterApiKey)
        assertFalse(viewModel.uiState.value.isReadyForChat)

        viewModel.onAction(SettingsAction.UpdateChatAgentApiKeyDraft("other-secret"))
        viewModel.onAction(SettingsAction.SaveChatAgentApiKey)
        assertTrue(viewModel.uiState.value.hasChatAgentApiKey)
        assertTrue(viewModel.uiState.value.isReadyForChat)
        assertFalse(viewModel.uiState.value.isReadyForSession)
    }

    @Test
    fun chatAdditionalPromptAndHistoryAreIndependentOfLivePrompt() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        viewModel.onAction(SettingsAction.SelectPromptEditorTab(PromptEditorTab.CHAT))
        assertEquals(PromptEditorTab.CHAT, viewModel.uiState.value.selectedPromptTab)

        viewModel.onAction(SettingsAction.UpdateChatAdditionalSystemPromptDraft("Correct gently."))
        viewModel.onAction(SettingsAction.SaveChatAdditionalSystemPrompt)

        assertEquals("Correct gently.", viewModel.uiState.value.chatAdditionalSystemPrompt)
        assertEquals(
            AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT,
            viewModel.uiState.value.additionalSystemPrompt,
        )
        assertEquals(listOf("Correct gently."), viewModel.uiState.value.chatPromptHistory.map { it.text })
        assertTrue(viewModel.uiState.value.promptHistory.isEmpty())

        val entryId = viewModel.uiState.value.chatPromptHistory.single().id
        viewModel.onAction(SettingsAction.ClearChatAdditionalSystemPrompt)
        assertEquals("", viewModel.uiState.value.chatAdditionalSystemPrompt)

        viewModel.onAction(SettingsAction.SelectChatPromptHistoryEntry(entryId))
        assertEquals("Correct gently.", viewModel.uiState.value.chatAdditionalSystemPrompt)

        viewModel.onAction(SettingsAction.DeleteChatPromptHistoryEntry(entryId))
        assertTrue(viewModel.uiState.value.chatPromptHistory.isEmpty())
        assertEquals("Correct gently.", viewModel.uiState.value.chatAdditionalSystemPrompt)
    }

    @Test
    fun reasoningEffortsDefaultToAutoAndSupportedSetsDeriveFromCatalog() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        val state = viewModel.uiState.value
        assertEquals(ReasoningEffort.AUTO, state.stsReasoningEffort)
        assertEquals(ReasoningEffort.AUTO, state.summarizationReasoningEffort)
        assertEquals(ReasoningEffort.AUTO, state.chatAgentReasoningEffort)
        assertEquals(
            setOf(ReasoningEffort.NONE, ReasoningEffort.HIGH),
            state.stsSupportedReasoningEfforts,
        )
        assertEquals(
            setOf(
                ReasoningEffort.LOW,
                ReasoningEffort.MEDIUM,
                ReasoningEffort.HIGH,
                ReasoningEffort.XHIGH,
            ),
            state.summarizationSupportedReasoningEfforts,
        )
        assertEquals(
            state.summarizationSupportedReasoningEfforts,
            state.chatAgentSupportedReasoningEfforts,
        )
    }

    @Test
    fun reasoningEffortSelectionPersistsPerRoleAndPickerClosesOnSelect() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        viewModel.onAction(SettingsAction.OpenStsReasoningEffortPicker)
        assertTrue(viewModel.uiState.value.showStsReasoningEffortPicker)
        viewModel.onAction(SettingsAction.SelectStsReasoningEffort(ReasoningEffort.NONE))
        assertFalse(viewModel.uiState.value.showStsReasoningEffortPicker)
        assertEquals(ReasoningEffort.NONE, viewModel.uiState.value.stsReasoningEffort)
        assertEquals(ReasoningEffort.NONE, repository.currentSettings().stsReasoningEffort)

        viewModel.onAction(SettingsAction.OpenSummarizationReasoningEffortPicker)
        assertTrue(viewModel.uiState.value.showSummarizationReasoningEffortPicker)
        viewModel.onAction(SettingsAction.DismissSummarizationReasoningEffortPicker)
        assertFalse(viewModel.uiState.value.showSummarizationReasoningEffortPicker)
        assertEquals(ReasoningEffort.AUTO, viewModel.uiState.value.summarizationReasoningEffort)
        viewModel.onAction(SettingsAction.OpenSummarizationReasoningEffortPicker)
        viewModel.onAction(SettingsAction.SelectSummarizationReasoningEffort(ReasoningEffort.LOW))
        assertFalse(viewModel.uiState.value.showSummarizationReasoningEffortPicker)
        assertEquals(ReasoningEffort.LOW, viewModel.uiState.value.summarizationReasoningEffort)

        viewModel.onAction(SettingsAction.OpenChatAgentReasoningEffortPicker)
        assertTrue(viewModel.uiState.value.showChatAgentReasoningEffortPicker)
        viewModel.onAction(SettingsAction.SelectChatAgentReasoningEffort(ReasoningEffort.MEDIUM))
        assertFalse(viewModel.uiState.value.showChatAgentReasoningEffortPicker)
        assertEquals(ReasoningEffort.MEDIUM, viewModel.uiState.value.chatAgentReasoningEffort)

        // Each role persisted independently; re-selecting Auto is always allowed.
        val stored = repository.currentSettings()
        assertEquals(ReasoningEffort.NONE, stored.stsReasoningEffort)
        assertEquals(ReasoningEffort.LOW, stored.summarizationReasoningEffort)
        assertEquals(ReasoningEffort.MEDIUM, stored.chatAgentReasoningEffort)

        viewModel.onAction(SettingsAction.SelectStsReasoningEffort(ReasoningEffort.AUTO))
        assertEquals(ReasoningEffort.AUTO, repository.currentSettings().stsReasoningEffort)
        assertEquals(ReasoningEffort.LOW, repository.currentSettings().summarizationReasoningEffort)
    }

    @Test
    fun switchingToUnsupportedModelResetsOnlyThatRolesEffort() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        viewModel.onAction(SettingsAction.SelectStsReasoningEffort(ReasoningEffort.HIGH))
        viewModel.onAction(SettingsAction.SelectSummarizationReasoningEffort(ReasoningEffort.HIGH))
        viewModel.onAction(SettingsAction.SelectChatAgentReasoningEffort(ReasoningEffort.MEDIUM))

        viewModel.onAction(SettingsAction.SelectSummarizationModel("grok-4.20-non-reasoning"))

        val state = viewModel.uiState.value
        assertEquals(ReasoningEffort.AUTO, state.summarizationReasoningEffort)
        assertTrue(state.summarizationSupportedReasoningEfforts.isEmpty())
        assertEquals(ReasoningEffort.HIGH, state.stsReasoningEffort)
        assertEquals(ReasoningEffort.MEDIUM, state.chatAgentReasoningEffort)

        val stored = repository.currentSettings()
        assertEquals(ReasoningEffort.AUTO, stored.summarizationReasoningEffort)
        assertEquals(ReasoningEffort.HIGH, stored.stsReasoningEffort)
        assertEquals(ReasoningEffort.MEDIUM, stored.chatAgentReasoningEffort)

        // The picker does not open for a model without reasoning support.
        viewModel.onAction(SettingsAction.OpenSummarizationReasoningEffortPicker)
        assertFalse(viewModel.uiState.value.showSummarizationReasoningEffortPicker)
    }

    @Test
    fun switchingToSupportedModelKeepsSelectedEffort() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        viewModel.onAction(SettingsAction.SelectChatAgentReasoningEffort(ReasoningEffort.LOW))
        viewModel.onAction(SettingsAction.SelectSummarizationReasoningEffort(ReasoningEffort.LOW))

        // grok-4.6 supports Low just like grok-4.7, so both efforts survive.
        viewModel.onAction(SettingsAction.SelectChatAgentModel("grok-4.6"))
        viewModel.onAction(SettingsAction.SelectSummarizationModel("grok-4.6"))

        assertEquals(ReasoningEffort.LOW, viewModel.uiState.value.chatAgentReasoningEffort)
        assertEquals(ReasoningEffort.LOW, viewModel.uiState.value.summarizationReasoningEffort)
        assertEquals(ReasoningEffort.LOW, repository.currentSettings().chatAgentReasoningEffort)
        assertEquals(ReasoningEffort.LOW, repository.currentSettings().summarizationReasoningEffort)
    }

    @Test
    fun searchedModelReasoningEffortsSurviveRestartViaCatalogCache() = runTest {
        val searchedModel = "anthropic/claude-sonnet-5.6"
        val cachedEfforts = setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH)
        val initial = AppSettings(
            summarizationModelName = searchedModel,
            chatAgentModelName = searchedModel,
        )

        // Fresh ViewModel (restart): the model is in no local list, so support
        // must come from the cache-aware resolver, not selection-time state.
        val catalog = FakeProviderCatalog().apply {
            cachedReasoningEffortsByModel = mapOf(searchedModel to cachedEfforts)
        }
        val viewModel = SettingsViewModel(FakeSettingsRepository(initial), catalog)

        val state = viewModel.uiState.value
        assertEquals(cachedEfforts, state.summarizationSupportedReasoningEfforts)
        assertEquals(cachedEfforts, state.chatAgentSupportedReasoningEfforts)

        viewModel.onAction(SettingsAction.OpenSummarizationReasoningEffortPicker)
        assertTrue(viewModel.uiState.value.showSummarizationReasoningEffortPicker)
        viewModel.onAction(SettingsAction.SelectSummarizationReasoningEffort(ReasoningEffort.MEDIUM))
        assertEquals(ReasoningEffort.MEDIUM, viewModel.uiState.value.summarizationReasoningEffort)

        // Same persisted model with an empty cache stays unsupported.
        val uncachedViewModel = SettingsViewModel(FakeSettingsRepository(initial), FakeProviderCatalog())
        val uncachedState = uncachedViewModel.uiState.value
        assertTrue(uncachedState.summarizationSupportedReasoningEfforts.isEmpty())
        uncachedViewModel.onAction(SettingsAction.OpenSummarizationReasoningEffortPicker)
        assertFalse(uncachedViewModel.uiState.value.showSummarizationReasoningEffortPicker)
    }

    @Test
    fun switchingProviderResetsEffortsUnsupportedByNewDefaultModels() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository, FakeProviderCatalog())

        viewModel.onAction(SettingsAction.SelectStsReasoningEffort(ReasoningEffort.HIGH))
        viewModel.onAction(SettingsAction.SelectSummarizationReasoningEffort(ReasoningEffort.HIGH))
        viewModel.onAction(SettingsAction.SelectChatAgentReasoningEffort(ReasoningEffort.LOW))

        // other_voice defaults (other-voice-1.0 / other-summary-1) support no
        // reasoning effort, so the Live roles reset; Chat Agent is independent.
        viewModel.onAction(SettingsAction.SelectProvider("other_voice"))

        val state = viewModel.uiState.value
        assertEquals(ReasoningEffort.AUTO, state.stsReasoningEffort)
        assertEquals(ReasoningEffort.AUTO, state.summarizationReasoningEffort)
        assertEquals(ReasoningEffort.LOW, state.chatAgentReasoningEffort)
        assertTrue(state.stsSupportedReasoningEfforts.isEmpty())
        assertTrue(state.summarizationSupportedReasoningEfforts.isEmpty())

        val stored = repository.currentSettings()
        assertEquals(ReasoningEffort.AUTO, stored.stsReasoningEffort)
        assertEquals(ReasoningEffort.AUTO, stored.summarizationReasoningEffort)
        assertEquals(ReasoningEffort.LOW, stored.chatAgentReasoningEffort)
    }
}
