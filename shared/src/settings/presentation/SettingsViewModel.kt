package de.franzsw.ststutor.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.franzsw.ststutor.core.usage.domain.UsageRepository
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.LanguagePresets
import de.franzsw.ststutor.settings.domain.ProviderCatalog
import de.franzsw.ststutor.settings.domain.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val providerCatalog: ProviderCatalog,
    private val usageRepository: UsageRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settingsState.collect { domainState ->
                val settings = domainState.settings
                val providers = providerCatalog.availableProviders()
                val knownProviderIds = providers.map { it.id }
                val effectiveProviderId = when {
                    providers.isEmpty() -> settings.providerId
                    settings.providerId in knownProviderIds -> settings.providerId
                    else -> providerCatalog.defaultProviderId() ?: providers.firstOrNull()?.id ?: settings.providerId
                }
                val models = if (providers.isEmpty()) {
                    emptyList()
                } else {
                    providerCatalog.modelsForProvider(effectiveProviderId)
                }
                val knownModelIds = models.map { it.id }
                val defaultModel = providerCatalog.defaultModelNameForProvider(effectiveProviderId)
                val effectiveModelName = when {
                    models.isEmpty() -> settings.modelName
                    settings.modelName in knownModelIds -> settings.modelName
                    else -> defaultModel ?: models.firstOrNull()?.id ?: settings.modelName
                }
                val summarizationModels = if (providers.isEmpty()) {
                    emptyList()
                } else {
                    providerCatalog.summarizationModelsForProvider(effectiveProviderId)
                }
                val knownSummarizationModelIds = summarizationModels.map { it.id }
                val defaultSummarizationModel =
                    providerCatalog.defaultSummarizationModelNameForProvider(effectiveProviderId)
                val effectiveSummarizationModelName = when {
                    summarizationModels.isEmpty() -> settings.summarizationModelName
                    settings.summarizationModelName in knownSummarizationModelIds -> settings.summarizationModelName
                    else -> defaultSummarizationModel
                        ?: summarizationModels.firstOrNull()?.id
                        ?: settings.summarizationModelName
                }
                val fellBack = providers.isNotEmpty() &&
                    (effectiveProviderId != settings.providerId || effectiveModelName != settings.modelName)

                val chatSttProviders = providerCatalog.availableChatSttProviders()
                val chatSttModels = providerCatalog.chatSttModelsForProvider(settings.chatSttProviderId)
                val chatTtsProviders = providerCatalog.availableChatTtsProviders()
                val chatTtsModels = providerCatalog.chatTtsModelsForProvider(settings.chatTtsProviderId)
                val chatAgentProviders = providerCatalog.availableChatAgentProviders()
                val effectiveChatAgentProviderId = when {
                    chatAgentProviders.isEmpty() -> settings.chatAgentProviderId
                    settings.chatAgentProviderId in chatAgentProviders.map { it.id } -> settings.chatAgentProviderId
                    else -> chatAgentProviders.firstOrNull()?.id ?: settings.chatAgentProviderId
                }
                val chatAgentModels = if (chatAgentProviders.isEmpty()) {
                    emptyList()
                } else {
                    providerCatalog.chatAgentModelsForProvider(effectiveChatAgentProviderId)
                }
                val defaultChatAgentModel =
                    providerCatalog.defaultChatAgentModelNameForProvider(effectiveChatAgentProviderId)
                val effectiveChatAgentModelName = when {
                    chatAgentModels.isEmpty() -> settings.chatAgentModelName
                    settings.chatAgentModelName in chatAgentModels.map { it.id } -> settings.chatAgentModelName
                    else -> defaultChatAgentModel
                        ?: chatAgentModels.firstOrNull()?.id
                        ?: settings.chatAgentModelName
                }

                _uiState.update { current ->
                    val targetChanged = current.isLoading || current.targetLanguage != settings.targetLanguage
                    val userChanged = current.isLoading || current.userLanguage != settings.userLanguage
                    val useSavedPrompt = current.isLoading ||
                        (!current.isSavingAdditionalSystemPrompt &&
                            current.additionalSystemPromptDraft == current.additionalSystemPrompt)
                    val useSavedChatPrompt = current.isLoading ||
                        (!current.isSavingChatAdditionalSystemPrompt &&
                            current.chatAdditionalSystemPromptDraft == current.chatAdditionalSystemPrompt)
                    val useSavedSummarizationPrompt = current.isLoading ||
                        (!current.isSavingSummarizationSystemPrompt &&
                            current.summarizationSystemPromptDraft == current.summarizationSystemPrompt)
                    val useSavedVoiceId = current.isLoading ||
                        current.chatTtsVoiceIdDraft == current.chatTtsVoiceId

                    current.copy(
                        targetLanguage = settings.targetLanguage,
                        userLanguage = settings.userLanguage,
                        targetLanguageDraft = if (targetChanged) settings.targetLanguage else current.targetLanguageDraft,
                        userLanguageDraft = if (userChanged) settings.userLanguage else current.userLanguageDraft,
                        additionalSystemPrompt = settings.additionalSystemPrompt,
                        additionalSystemPromptDraft = if (useSavedPrompt) {
                            settings.additionalSystemPrompt
                        } else {
                            current.additionalSystemPromptDraft
                        },
                        chatAdditionalSystemPrompt = settings.chatAdditionalSystemPrompt,
                        chatAdditionalSystemPromptDraft = if (useSavedChatPrompt) {
                            settings.chatAdditionalSystemPrompt
                        } else {
                            current.chatAdditionalSystemPromptDraft
                        },
                        summarizationSystemPrompt = settings.summarizationSystemPrompt,
                        summarizationSystemPromptDraft = if (useSavedSummarizationPrompt) {
                            settings.summarizationSystemPrompt
                        } else {
                            current.summarizationSystemPromptDraft
                        },
                        isCustomTargetLanguageSelected = if (targetChanged) {
                            LanguagePresets.findByCodeOrName(settings.targetLanguage) == null
                        } else {
                            current.isCustomTargetLanguageSelected
                        },
                        isCustomUserLanguageSelected = if (userChanged) {
                            LanguagePresets.findByCodeOrName(settings.userLanguage) == null
                        } else {
                            current.isCustomUserLanguageSelected
                        },
                        cefrLevel = settings.cefrLevel,
                        providerId = effectiveProviderId,
                        modelName = effectiveModelName,
                        summarizationModelName = effectiveSummarizationModelName,
                        availableProviders = providers,
                        availableModels = models,
                        availableSummarizationModels = summarizationModels,
                        providerKeyStatus = domainState.providerKeyStatus,
                        hasApiKey = domainState.hasApiKey,
                        isReadyForSession = domainState.isReadyForSession,
                        chatSttProviderId = settings.chatSttProviderId,
                        chatSttModelName = settings.chatSttModelName,
                        chatTtsProviderId = settings.chatTtsProviderId,
                        chatTtsModelName = settings.chatTtsModelName,
                        chatTtsVoiceId = settings.chatTtsVoiceId,
                        chatTtsVoiceIdDraft = if (useSavedVoiceId) {
                            settings.chatTtsVoiceId
                        } else {
                            current.chatTtsVoiceIdDraft
                        },
                        chatAgentProviderId = effectiveChatAgentProviderId,
                        chatAgentModelName = effectiveChatAgentModelName,
                        chatAutoPlayReplies = settings.chatAutoPlayReplies,
                        availableChatSttProviders = chatSttProviders,
                        availableChatSttModels = chatSttModels,
                        availableChatTtsProviders = chatTtsProviders,
                        availableChatTtsModels = chatTtsModels,
                        availableChatAgentProviders = chatAgentProviders,
                        availableChatAgentModels = chatAgentModels,
                        hasOpenRouterApiKey = domainState.providerKeyStatus[AppSettings.OPENROUTER_PROVIDER_ID] == true,
                        hasChatAgentApiKey = domainState.providerKeyStatus[effectiveChatAgentProviderId] == true,
                        isReadyForChat = domainState.isReadyForChat,
                        statusMessage = if (fellBack) {
                            "Saved provider or model is no longer available. Using default provider/model."
                        } else {
                            current.statusMessage
                        },
                        isLoading = false,
                    )
                }
            }
        }

        usageRepository?.let { repo ->
            viewModelScope.launch {
                repo.observeUsage().collect { usage ->
                    _uiState.update { current ->
                        current.copy(usageByModel = usage)
                    }
                }
            }
        }

        viewModelScope.launch {
            settingsRepository.promptHistory.collect { history ->
                _uiState.update { current ->
                    current.copy(promptHistory = history)
                }
            }
        }

        viewModelScope.launch {
            settingsRepository.chatPromptHistory.collect { history ->
                _uiState.update { current ->
                    current.copy(chatPromptHistory = history)
                }
            }
        }
    }

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SelectTargetLanguagePreset -> {
                viewModelScope.launch {
                    settingsRepository.updateTargetLanguage(action.option.code)
                    _uiState.update {
                        it.copy(
                            isCustomTargetLanguageSelected = false,
                            targetLanguageDraft = action.option.code,
                            validationError = null,
                            statusMessage = "Target language set to ${action.option.displayName}.",
                        )
                    }
                }
            }

            SettingsAction.SelectCustomTargetLanguage -> {
                _uiState.update {
                    it.copy(
                        isCustomTargetLanguageSelected = true,
                        validationError = null,
                    )
                }
            }

            is SettingsAction.UpdateTargetLanguageDraft -> {
                _uiState.update {
                    it.copy(
                        targetLanguageDraft = action.value,
                        validationError = null,
                    )
                }
            }

            SettingsAction.SaveCustomTargetLanguage -> {
                val draft = _uiState.value.targetLanguageDraft.trim()
                if (draft.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            validationError = "Target language cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateTargetLanguage(draft)
                    _uiState.update {
                        it.copy(
                            targetLanguageDraft = draft,
                            isCustomTargetLanguageSelected = LanguagePresets.findByCodeOrName(draft) == null,
                            validationError = null,
                            statusMessage = "Target language saved.",
                        )
                    }
                }
            }

            is SettingsAction.SelectUserLanguagePreset -> {
                viewModelScope.launch {
                    settingsRepository.updateUserLanguage(action.option.code)
                    _uiState.update {
                        it.copy(
                            isCustomUserLanguageSelected = false,
                            userLanguageDraft = action.option.code,
                            validationError = null,
                            statusMessage = "Native language set to ${action.option.displayName}.",
                        )
                    }
                }
            }

            SettingsAction.SelectCustomUserLanguage -> {
                _uiState.update {
                    it.copy(
                        isCustomUserLanguageSelected = true,
                        validationError = null,
                    )
                }
            }

            is SettingsAction.UpdateUserLanguageDraft -> {
                _uiState.update {
                    it.copy(
                        userLanguageDraft = action.value,
                        validationError = null,
                    )
                }
            }

            SettingsAction.SaveCustomUserLanguage -> {
                val draft = _uiState.value.userLanguageDraft.trim()
                if (draft.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            validationError = "Native language cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateUserLanguage(draft)
                    _uiState.update {
                        it.copy(
                            userLanguageDraft = draft,
                            isCustomUserLanguageSelected = LanguagePresets.findByCodeOrName(draft) == null,
                            validationError = null,
                            statusMessage = "Native language saved.",
                        )
                    }
                }
            }

            is SettingsAction.SelectCefrLevel -> {
                viewModelScope.launch {
                    settingsRepository.updateCefrLevel(action.level)
                    _uiState.update {
                        it.copy(
                            validationError = null,
                            statusMessage = "CEFR level set to ${action.level.code}.",
                        )
                    }
                }
            }

            SettingsAction.OpenProviderPicker -> {
                _uiState.update { it.copy(showProviderPicker = true) }
            }

            SettingsAction.DismissProviderPicker -> {
                _uiState.update { it.copy(showProviderPicker = false) }
            }

            is SettingsAction.SelectProvider -> {
                val selectedId = action.providerId.trim()
                if (selectedId.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showProviderPicker = false,
                            validationError = "Provider cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val providers = providerCatalog.availableProviders()
                val knownIds = providers.map { it.id }
                if (providers.isNotEmpty() && selectedId !in knownIds) {
                    _uiState.update {
                        it.copy(
                            showProviderPicker = false,
                            validationError = "Selected provider is not available.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val switchedProvider = selectedId != _uiState.value.providerId
                val currentModel = _uiState.value.modelName
                val models = providerCatalog.modelsForProvider(selectedId)
                val defaultModel = providerCatalog.defaultModelNameForProvider(selectedId)
                val needsModelReset = models.isNotEmpty() && currentModel !in models.map { it.id }
                val newModel = if (needsModelReset) {
                    defaultModel ?: models.firstOrNull()?.id ?: currentModel
                } else {
                    currentModel
                }
                val currentSummarizationModel = _uiState.value.summarizationModelName
                val summarizationModels = providerCatalog.summarizationModelsForProvider(selectedId)
                val defaultSummarizationModel = providerCatalog.defaultSummarizationModelNameForProvider(selectedId)
                val needsSummarizationModelReset =
                    summarizationModels.isNotEmpty() &&
                        currentSummarizationModel !in summarizationModels.map { it.id }
                val newSummarizationModel = if (needsSummarizationModelReset) {
                    defaultSummarizationModel
                        ?: summarizationModels.firstOrNull()?.id
                        ?: currentSummarizationModel
                } else {
                    currentSummarizationModel
                }
                viewModelScope.launch {
                    settingsRepository.updateProviderId(selectedId)
                    if (needsModelReset && newModel.isNotBlank()) {
                        settingsRepository.updateModelName(newModel)
                    }
                    if (needsSummarizationModelReset && newSummarizationModel.isNotBlank()) {
                        settingsRepository.updateSummarizationModelName(newSummarizationModel)
                    }
                    _uiState.update {
                        it.copy(
                            providerId = selectedId,
                            modelName = newModel,
                            summarizationModelName = newSummarizationModel,
                            availableModels = models,
                            availableSummarizationModels = summarizationModels,
                            showProviderPicker = false,
                            apiKeyDraft = if (switchedProvider) "" else it.apiKeyDraft,
                            isApiKeyVisible = if (switchedProvider) false else it.isApiKeyVisible,
                            validationError = null,
                            statusMessage = if (needsModelReset) {
                                "Provider updated. Model reset to $newModel."
                            } else {
                                "Provider updated."
                            },
                        )
                    }
                }
            }

            SettingsAction.OpenModelPicker -> {
                _uiState.update { it.copy(showModelPicker = true) }
            }

            SettingsAction.DismissModelPicker -> {
                _uiState.update { it.copy(showModelPicker = false) }
            }

            is SettingsAction.SelectModel -> {
                val selected = action.modelName.trim()
                if (selected.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showModelPicker = false,
                            validationError = "Model name cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val currentProvider = _uiState.value.providerId
                val supported = providerCatalog.modelsForProvider(currentProvider)
                if (supported.isNotEmpty() && selected !in supported.map { it.id }) {
                    _uiState.update {
                        it.copy(
                            showModelPicker = false,
                            validationError = "Selected model is not supported by the current provider.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateModelName(selected)
                    _uiState.update {
                        it.copy(
                            modelName = selected,
                            showModelPicker = false,
                            validationError = null,
                            statusMessage = "Model name saved.",
                        )
                    }
                }
            }

            SettingsAction.OpenSummarizationModelPicker -> {
                _uiState.update { it.copy(showSummarizationModelPicker = true) }
            }

            SettingsAction.DismissSummarizationModelPicker -> {
                _uiState.update { it.copy(showSummarizationModelPicker = false) }
            }

            is SettingsAction.SelectSummarizationModel -> {
                val selected = action.modelName.trim()
                if (selected.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showSummarizationModelPicker = false,
                            validationError = "Summarization model name cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val currentProvider = _uiState.value.providerId
                val supported = providerCatalog.summarizationModelsForProvider(currentProvider)
                if (supported.isNotEmpty() && selected !in supported.map { it.id }) {
                    _uiState.update {
                        it.copy(
                            showSummarizationModelPicker = false,
                            validationError = "Selected summarization model is not supported by the current provider.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateSummarizationModelName(selected)
                    _uiState.update {
                        it.copy(
                            summarizationModelName = selected,
                            showSummarizationModelPicker = false,
                            validationError = null,
                            statusMessage = "Summarization model saved.",
                        )
                    }
                }
            }

            is SettingsAction.UpdateAdditionalSystemPromptDraft -> {
                if (!_uiState.value.isSavingAdditionalSystemPrompt) {
                    _uiState.update { it.copy(additionalSystemPromptDraft = action.value) }
                }
            }

            SettingsAction.SaveAdditionalSystemPrompt ->
                commitAdditionalSystemPrompt(
                    promptOverride = _uiState.value.additionalSystemPromptDraft.ifBlank { "" },
                    recordHistory = true,
                )

            SettingsAction.ResetAdditionalSystemPrompt -> commitAdditionalSystemPrompt(promptOverride = null)

            SettingsAction.ClearAdditionalSystemPrompt -> commitAdditionalSystemPrompt(promptOverride = "")

            is SettingsAction.SelectPromptHistoryEntry -> {
                val entry = _uiState.value.promptHistory.firstOrNull { it.id == action.id } ?: return
                commitAdditionalSystemPrompt(
                    promptOverride = entry.text,
                    recordHistory = false,
                )
            }

            is SettingsAction.DeletePromptHistoryEntry -> {
                viewModelScope.launch {
                    settingsRepository.deletePromptHistoryEntry(action.id)
                }
            }

            is SettingsAction.UpdateApiKeyDraft -> {
                _uiState.update {
                    it.copy(
                        apiKeyDraft = action.value,
                        validationError = null,
                    )
                }
            }

            SettingsAction.ToggleApiKeyVisibility -> {
                _uiState.update { it.copy(isApiKeyVisible = !it.isApiKeyVisible) }
            }

            SettingsAction.SaveApiKey -> {
                val draft = _uiState.value.apiKeyDraft.trim()
                if (draft.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            validationError = "API key cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val activeProviderId = _uiState.value.providerId
                viewModelScope.launch {
                    _uiState.update { it.copy(isSaving = true) }
                    settingsRepository.saveApiKey(activeProviderId, draft)
                    _uiState.update {
                        it.copy(
                            apiKeyDraft = "",
                            isApiKeyVisible = false,
                            isSaving = false,
                            validationError = null,
                            statusMessage = "API key saved securely.",
                        )
                    }
                    _events.trySend(SettingsEvent.Feedback("API key saved securely."))
                }
            }

            SettingsAction.RequestClearApiKey -> {
                _uiState.update { it.copy(showClearApiKeyDialog = true) }
            }

            SettingsAction.DismissClearApiKeyDialog -> {
                _uiState.update { it.copy(showClearApiKeyDialog = false) }
            }

            SettingsAction.ConfirmClearApiKey -> {
                val activeProviderId = _uiState.value.providerId
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(
                            showClearApiKeyDialog = false,
                            isSaving = true,
                        )
                    }
                    settingsRepository.clearApiKey(activeProviderId)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            validationError = null,
                            statusMessage = "API key cleared.",
                        )
                    }
                    _events.trySend(SettingsEvent.Feedback("API key cleared."))
                }
            }

            SettingsAction.DismissFeedback -> {
                _uiState.update {
                    it.copy(
                        validationError = null,
                        statusMessage = null,
                    )
                }
            }

            SettingsAction.OpenChatSttModelPicker -> {
                _uiState.update { it.copy(showChatSttModelPicker = true) }
            }

            SettingsAction.DismissChatSttModelPicker -> {
                _uiState.update { it.copy(showChatSttModelPicker = false) }
            }

            is SettingsAction.SelectChatSttModel -> {
                val selected = action.modelName.trim()
                if (selected.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showChatSttModelPicker = false,
                            validationError = "Chat STT model name cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val supported = providerCatalog.chatSttModelsForProvider(_uiState.value.chatSttProviderId)
                if (supported.isNotEmpty() && selected !in supported.map { it.id }) {
                    _uiState.update {
                        it.copy(
                            showChatSttModelPicker = false,
                            validationError = "Selected Chat STT model is not supported.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateChatSttModelName(selected)
                    _uiState.update {
                        it.copy(
                            chatSttModelName = selected,
                            showChatSttModelPicker = false,
                            validationError = null,
                            statusMessage = "Chat STT model saved.",
                        )
                    }
                }
            }

            SettingsAction.OpenChatTtsModelPicker -> {
                _uiState.update { it.copy(showChatTtsModelPicker = true) }
            }

            SettingsAction.DismissChatTtsModelPicker -> {
                _uiState.update { it.copy(showChatTtsModelPicker = false) }
            }

            is SettingsAction.SelectChatTtsModel -> {
                val selected = action.modelName.trim()
                if (selected.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showChatTtsModelPicker = false,
                            validationError = "Chat TTS model name cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val supported = providerCatalog.chatTtsModelsForProvider(_uiState.value.chatTtsProviderId)
                if (supported.isNotEmpty() && selected !in supported.map { it.id }) {
                    _uiState.update {
                        it.copy(
                            showChatTtsModelPicker = false,
                            validationError = "Selected Chat TTS model is not supported.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateChatTtsModelName(selected)
                    _uiState.update {
                        it.copy(
                            chatTtsModelName = selected,
                            showChatTtsModelPicker = false,
                            validationError = null,
                            statusMessage = "Chat TTS model saved.",
                        )
                    }
                }
            }

            is SettingsAction.UpdateChatTtsVoiceIdDraft -> {
                _uiState.update {
                    it.copy(
                        chatTtsVoiceIdDraft = action.value,
                        validationError = null,
                    )
                }
            }

            SettingsAction.SaveChatTtsVoiceId -> {
                val draft = _uiState.value.chatTtsVoiceIdDraft.trim()
                if (draft.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            validationError = "Chat TTS Voice ID cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateChatTtsVoiceId(draft)
                    _uiState.update {
                        it.copy(
                            chatTtsVoiceId = draft,
                            chatTtsVoiceIdDraft = draft,
                            validationError = null,
                            statusMessage = "Chat TTS Voice ID saved.",
                        )
                    }
                }
            }

            SettingsAction.OpenChatAgentProviderPicker -> {
                _uiState.update { it.copy(showChatAgentProviderPicker = true) }
            }

            SettingsAction.DismissChatAgentProviderPicker -> {
                _uiState.update { it.copy(showChatAgentProviderPicker = false) }
            }

            is SettingsAction.SelectChatAgentProvider -> {
                val selectedId = action.providerId.trim()
                if (selectedId.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showChatAgentProviderPicker = false,
                            validationError = "Chat Agent provider cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val providers = providerCatalog.availableChatAgentProviders()
                if (providers.isNotEmpty() && selectedId !in providers.map { it.id }) {
                    _uiState.update {
                        it.copy(
                            showChatAgentProviderPicker = false,
                            validationError = "Selected Chat Agent provider is not available.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val switchedProvider = selectedId != _uiState.value.chatAgentProviderId
                val currentModel = _uiState.value.chatAgentModelName
                val models = providerCatalog.chatAgentModelsForProvider(selectedId)
                val defaultModel = providerCatalog.defaultChatAgentModelNameForProvider(selectedId)
                val needsModelReset = models.isNotEmpty() && currentModel !in models.map { it.id }
                val newModel = if (needsModelReset) {
                    defaultModel ?: models.firstOrNull()?.id ?: currentModel
                } else {
                    currentModel
                }
                viewModelScope.launch {
                    settingsRepository.updateChatAgentProviderId(selectedId)
                    if (needsModelReset && newModel.isNotBlank()) {
                        settingsRepository.updateChatAgentModelName(newModel)
                    }
                    _uiState.update {
                        it.copy(
                            chatAgentProviderId = selectedId,
                            chatAgentModelName = newModel,
                            availableChatAgentModels = models,
                            showChatAgentProviderPicker = false,
                            chatAgentApiKeyDraft = if (switchedProvider) "" else it.chatAgentApiKeyDraft,
                            isChatAgentApiKeyVisible = if (switchedProvider) false else it.isChatAgentApiKeyVisible,
                            validationError = null,
                            statusMessage = if (needsModelReset) {
                                "Chat Agent provider updated. Model reset to $newModel."
                            } else {
                                "Chat Agent provider updated."
                            },
                        )
                    }
                }
            }

            SettingsAction.OpenChatAgentModelPicker -> {
                _uiState.update { it.copy(showChatAgentModelPicker = true) }
            }

            SettingsAction.DismissChatAgentModelPicker -> {
                _uiState.update { it.copy(showChatAgentModelPicker = false) }
            }

            is SettingsAction.SelectChatAgentModel -> {
                val selected = action.modelName.trim()
                if (selected.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showChatAgentModelPicker = false,
                            validationError = "Chat Agent model name cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val supported = providerCatalog.chatAgentModelsForProvider(_uiState.value.chatAgentProviderId)
                if (supported.isNotEmpty() && selected !in supported.map { it.id }) {
                    _uiState.update {
                        it.copy(
                            showChatAgentModelPicker = false,
                            validationError = "Selected Chat Agent model is not supported.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateChatAgentModelName(selected)
                    _uiState.update {
                        it.copy(
                            chatAgentModelName = selected,
                            showChatAgentModelPicker = false,
                            validationError = null,
                            statusMessage = "Chat Agent model saved.",
                        )
                    }
                }
            }

            is SettingsAction.ToggleChatAutoPlayReplies -> {
                viewModelScope.launch {
                    settingsRepository.updateChatAutoPlayReplies(action.enabled)
                }
            }

            is SettingsAction.UpdateOpenRouterApiKeyDraft -> {
                _uiState.update {
                    it.copy(
                        openRouterApiKeyDraft = action.value,
                        validationError = null,
                    )
                }
            }

            SettingsAction.ToggleOpenRouterApiKeyVisibility -> {
                _uiState.update { it.copy(isOpenRouterApiKeyVisible = !it.isOpenRouterApiKeyVisible) }
            }

            SettingsAction.SaveOpenRouterApiKey -> {
                val draft = _uiState.value.openRouterApiKeyDraft.trim()
                if (draft.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            validationError = "OpenRouter API key cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    _uiState.update { it.copy(isSaving = true) }
                    settingsRepository.saveApiKey(AppSettings.OPENROUTER_PROVIDER_ID, draft)
                    _uiState.update {
                        it.copy(
                            openRouterApiKeyDraft = "",
                            isOpenRouterApiKeyVisible = false,
                            isSaving = false,
                            validationError = null,
                            statusMessage = "OpenRouter API key saved securely.",
                        )
                    }
                    _events.trySend(SettingsEvent.Feedback("OpenRouter API key saved securely."))
                }
            }

            SettingsAction.RequestClearOpenRouterApiKey -> {
                _uiState.update { it.copy(showClearOpenRouterApiKeyDialog = true) }
            }

            SettingsAction.DismissClearOpenRouterApiKeyDialog -> {
                _uiState.update { it.copy(showClearOpenRouterApiKeyDialog = false) }
            }

            SettingsAction.ConfirmClearOpenRouterApiKey -> {
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(
                            showClearOpenRouterApiKeyDialog = false,
                            isSaving = true,
                        )
                    }
                    settingsRepository.clearApiKey(AppSettings.OPENROUTER_PROVIDER_ID)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            validationError = null,
                            statusMessage = "OpenRouter API key cleared.",
                        )
                    }
                    _events.trySend(SettingsEvent.Feedback("OpenRouter API key cleared."))
                }
            }

            is SettingsAction.UpdateChatAgentApiKeyDraft -> {
                _uiState.update {
                    it.copy(
                        chatAgentApiKeyDraft = action.value,
                        validationError = null,
                    )
                }
            }

            SettingsAction.ToggleChatAgentApiKeyVisibility -> {
                _uiState.update { it.copy(isChatAgentApiKeyVisible = !it.isChatAgentApiKeyVisible) }
            }

            SettingsAction.SaveChatAgentApiKey -> {
                val draft = _uiState.value.chatAgentApiKeyDraft.trim()
                if (draft.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            validationError = "Chat Agent API key cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                val activeProviderId = _uiState.value.chatAgentProviderId
                viewModelScope.launch {
                    _uiState.update { it.copy(isSaving = true) }
                    settingsRepository.saveApiKey(activeProviderId, draft)
                    _uiState.update {
                        it.copy(
                            chatAgentApiKeyDraft = "",
                            isChatAgentApiKeyVisible = false,
                            isSaving = false,
                            validationError = null,
                            statusMessage = "Chat Agent API key saved securely.",
                        )
                    }
                    _events.trySend(SettingsEvent.Feedback("Chat Agent API key saved securely."))
                }
            }

            SettingsAction.RequestClearChatAgentApiKey -> {
                _uiState.update { it.copy(showClearChatAgentApiKeyDialog = true) }
            }

            SettingsAction.DismissClearChatAgentApiKeyDialog -> {
                _uiState.update { it.copy(showClearChatAgentApiKeyDialog = false) }
            }

            SettingsAction.ConfirmClearChatAgentApiKey -> {
                val activeProviderId = _uiState.value.chatAgentProviderId
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(
                            showClearChatAgentApiKeyDialog = false,
                            isSaving = true,
                        )
                    }
                    settingsRepository.clearApiKey(activeProviderId)
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            validationError = null,
                            statusMessage = "Chat Agent API key cleared.",
                        )
                    }
                    _events.trySend(SettingsEvent.Feedback("Chat Agent API key cleared."))
                }
            }

            is SettingsAction.SelectPromptEditorTab -> {
                _uiState.update { it.copy(selectedPromptTab = action.tab) }
            }

            is SettingsAction.UpdateChatAdditionalSystemPromptDraft -> {
                if (!_uiState.value.isSavingChatAdditionalSystemPrompt) {
                    _uiState.update { it.copy(chatAdditionalSystemPromptDraft = action.value) }
                }
            }

            SettingsAction.SaveChatAdditionalSystemPrompt ->
                commitChatAdditionalSystemPrompt(
                    promptOverride = _uiState.value.chatAdditionalSystemPromptDraft.ifBlank { "" },
                    recordHistory = true,
                )

            SettingsAction.ResetChatAdditionalSystemPrompt ->
                commitChatAdditionalSystemPrompt(promptOverride = null)

            SettingsAction.ClearChatAdditionalSystemPrompt ->
                commitChatAdditionalSystemPrompt(promptOverride = "")

            is SettingsAction.SelectChatPromptHistoryEntry -> {
                val entry = _uiState.value.chatPromptHistory.firstOrNull { it.id == action.id } ?: return
                commitChatAdditionalSystemPrompt(
                    promptOverride = entry.text,
                    recordHistory = false,
                )
            }

            is SettingsAction.DeleteChatPromptHistoryEntry -> {
                viewModelScope.launch {
                    settingsRepository.deleteChatPromptHistoryEntry(action.id)
                }
            }

            is SettingsAction.UpdateSummarizationSystemPromptDraft -> {
                if (!_uiState.value.isSavingSummarizationSystemPrompt) {
                    _uiState.update { it.copy(summarizationSystemPromptDraft = action.value) }
                }
            }

            SettingsAction.SaveSummarizationSystemPrompt ->
                commitSummarizationSystemPrompt(
                    promptOverride = _uiState.value.summarizationSystemPromptDraft.ifBlank { "" },
                )

            SettingsAction.ResetSummarizationSystemPrompt ->
                commitSummarizationSystemPrompt(promptOverride = null)

            SettingsAction.ClearSummarizationSystemPrompt ->
                commitSummarizationSystemPrompt(promptOverride = "")
        }
    }

    private fun commitAdditionalSystemPrompt(
        promptOverride: String?,
        recordHistory: Boolean = false,
    ) {
        if (_uiState.value.isSavingAdditionalSystemPrompt) return

        _uiState.update { it.copy(isSavingAdditionalSystemPrompt = true) }
        viewModelScope.launch {
            try {
                if (promptOverride == null) {
                    settingsRepository.resetAdditionalSystemPrompt()
                } else {
                    settingsRepository.updateAdditionalSystemPrompt(promptOverride)
                    if (recordHistory) {
                        settingsRepository.recordPromptHistory(promptOverride)
                    }
                }
                _uiState.update {
                    it.copy(
                        additionalSystemPromptDraft = promptOverride ?: AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT,
                        validationError = null,
                        statusMessage = "Additional system prompt updated.",
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(validationError = "Could not update the additional system prompt.", statusMessage = null)
                }
            } finally {
                _uiState.update { it.copy(isSavingAdditionalSystemPrompt = false) }
            }
        }
    }

    private fun commitSummarizationSystemPrompt(
        promptOverride: String?,
    ) {
        if (_uiState.value.isSavingSummarizationSystemPrompt) return

        _uiState.update { it.copy(isSavingSummarizationSystemPrompt = true) }
        viewModelScope.launch {
            try {
                if (promptOverride == null) {
                    settingsRepository.resetSummarizationSystemPrompt()
                } else {
                    settingsRepository.updateSummarizationSystemPrompt(promptOverride)
                }
                _uiState.update {
                    it.copy(
                        summarizationSystemPromptDraft = promptOverride
                            ?: AppSettings.DEFAULT_SUMMARIZATION_SYSTEM_PROMPT,
                        validationError = null,
                        statusMessage = "Summarization prompt updated.",
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(validationError = "Could not update the summarization prompt.", statusMessage = null)
                }
            } finally {
                _uiState.update { it.copy(isSavingSummarizationSystemPrompt = false) }
            }
        }
    }

    private fun commitChatAdditionalSystemPrompt(
        promptOverride: String?,
        recordHistory: Boolean = false,
    ) {
        if (_uiState.value.isSavingChatAdditionalSystemPrompt) return

        _uiState.update { it.copy(isSavingChatAdditionalSystemPrompt = true) }
        viewModelScope.launch {
            try {
                if (promptOverride == null) {
                    settingsRepository.resetChatAdditionalSystemPrompt()
                } else {
                    settingsRepository.updateChatAdditionalSystemPrompt(promptOverride)
                    if (recordHistory) {
                        settingsRepository.recordChatPromptHistory(promptOverride)
                    }
                }
                _uiState.update {
                    it.copy(
                        chatAdditionalSystemPromptDraft = promptOverride
                            ?: AppSettings.DEFAULT_CHAT_ADDITIONAL_SYSTEM_PROMPT,
                        validationError = null,
                        statusMessage = "Chat additional system prompt updated.",
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(validationError = "Could not update the Chat additional system prompt.", statusMessage = null)
                }
            } finally {
                _uiState.update { it.copy(isSavingChatAdditionalSystemPrompt = false) }
            }
        }
    }
}
