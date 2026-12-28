package de.franzsw.ststutor.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.pricing.ModelPricing
import de.franzsw.ststutor.core.presentation.design_system.format.formatCompactCount
import de.franzsw.ststutor.core.presentation.design_system.format.formatUsageDuration
import de.franzsw.ststutor.core.presentation.design_system.format.formatUsdCost
import de.franzsw.ststutor.core.presentation.platform.ToastManager
import de.franzsw.ststutor.core.presentation.platform.ToastType
import de.franzsw.ststutor.core.usage.domain.CategoryModelUsage
import de.franzsw.ststutor.core.usage.domain.UsageCategory
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import de.franzsw.ststutor.core.usage.domain.UsageRepository
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CustomModel
import de.franzsw.ststutor.settings.domain.LanguagePresets
import de.franzsw.ststutor.settings.domain.ModelRole
import de.franzsw.ststutor.settings.domain.ProviderCatalog
import de.franzsw.ststutor.settings.domain.ProviderModelOption
import de.franzsw.ststutor.settings.domain.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val providerCatalog: ProviderCatalog,
    private val usageRepository: UsageRepository? = null,
    private val toastManager: ToastManager = ToastManager(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var modelSearchJob: Job? = null

    // Role/provider the current [SettingsUiState.modelSearchResults] were
    // produced for; stale results from another role or provider must not
    // make a model selectable (see isModelAllowedForRole).
    private var modelSearchRole: ModelRole? = null
    private var modelSearchProviderId: String? = null

    init {
        viewModelScope.launch {
            combine(settingsRepository.settingsState, settingsRepository.customModels) { domainState, customModels ->
                domainState to customModels
            }.collect { (domainState, customModels) ->
                val settings = domainState.settings
                val providers = providerCatalog.availableProviders()
                val knownProviderIds = providers.map { it.id }
                val providerFellBack = providers.isNotEmpty() && settings.providerId !in knownProviderIds
                val effectiveProviderId = when {
                    providers.isEmpty() -> settings.providerId
                    settings.providerId in knownProviderIds -> settings.providerId
                    else -> providerCatalog.defaultProviderId() ?: providers.firstOrNull()?.id ?: settings.providerId
                }
                val models = if (providers.isEmpty()) {
                    emptyList()
                } else {
                    mergeCustomModels(
                        builtIn = providerCatalog.modelsForProvider(effectiveProviderId),
                        customModels = customModels,
                        providerId = effectiveProviderId,
                        role = ModelRole.VOICE,
                    )
                }
                val defaultModel = providerCatalog.defaultModelNameForProvider(effectiveProviderId)
                // Voice is allowlist-based (built-in realtime + custom models
                // in `models`), so a persisted model outside that set — e.g.
                // a text LLM saved before role filtering existed — resets to
                // the provider default instead of staying active.
                val voiceModelUnsupported = settings.modelName.isNotBlank() &&
                    models.isNotEmpty() &&
                    settings.modelName !in models.map { it.id }
                val effectiveModelName = when {
                    providerFellBack || voiceModelUnsupported ->
                        defaultModel ?: models.firstOrNull()?.id ?: settings.modelName
                    settings.modelName.isNotBlank() -> settings.modelName
                    else -> defaultModel ?: models.firstOrNull()?.id ?: settings.modelName
                }
                val summarizationModels = if (providers.isEmpty()) {
                    emptyList()
                } else {
                    mergeCustomModels(
                        builtIn = providerCatalog.summarizationModelsForProvider(effectiveProviderId),
                        customModels = customModels,
                        providerId = effectiveProviderId,
                        role = ModelRole.SUMMARIZATION,
                    )
                }
                val defaultSummarizationModel =
                    providerCatalog.defaultSummarizationModelNameForProvider(effectiveProviderId)
                val effectiveSummarizationModelName = when {
                    providerFellBack -> defaultSummarizationModel
                        ?: summarizationModels.firstOrNull()?.id
                        ?: settings.summarizationModelName
                    settings.summarizationModelName.isNotBlank() -> settings.summarizationModelName
                    else -> defaultSummarizationModel
                        ?: summarizationModels.firstOrNull()?.id
                        ?: settings.summarizationModelName
                }
                val fellBack = providerFellBack || voiceModelUnsupported
                // Cache-aware resolution (OpenRouter cache, then built-in)
                // first, local list second; null when neither offers support
                // so the selection-time snapshot below can still apply.
                val stsSupportedReasoningEfforts =
                    providerCatalog.supportedReasoningEfforts(effectiveProviderId, effectiveModelName)
                        .takeIf { it.isNotEmpty() }
                        ?: models.firstOrNull { it.id == effectiveModelName }
                            ?.supportedReasoningEfforts?.takeIf { it.isNotEmpty() }
                val summarizationSupportedReasoningEfforts =
                    providerCatalog.supportedReasoningEfforts(
                        effectiveProviderId,
                        effectiveSummarizationModelName,
                    ).takeIf { it.isNotEmpty() }
                        ?: summarizationModels.firstOrNull { it.id == effectiveSummarizationModelName }
                            ?.supportedReasoningEfforts?.takeIf { it.isNotEmpty() }

                val chatSttProviders = providerCatalog.availableChatSttProviders()
                val chatSttModels = mergeCustomModels(
                    builtIn = providerCatalog.chatSttModelsForProvider(settings.chatSttProviderId),
                    customModels = customModels,
                    providerId = settings.chatSttProviderId,
                    role = ModelRole.CHAT_STT,
                )
                val chatTtsProviders = providerCatalog.availableChatTtsProviders()
                val chatTtsModels = mergeCustomModels(
                    builtIn = providerCatalog.chatTtsModelsForProvider(settings.chatTtsProviderId),
                    customModels = customModels,
                    providerId = settings.chatTtsProviderId,
                    role = ModelRole.CHAT_TTS,
                )
                val chatAgentProviders = providerCatalog.availableChatAgentProviders()
                val chatAgentProviderFellBack =
                    chatAgentProviders.isNotEmpty() && settings.chatAgentProviderId !in chatAgentProviders.map { it.id }
                val effectiveChatAgentProviderId = when {
                    chatAgentProviders.isEmpty() -> settings.chatAgentProviderId
                    settings.chatAgentProviderId in chatAgentProviders.map { it.id } -> settings.chatAgentProviderId
                    else -> chatAgentProviders.firstOrNull()?.id ?: settings.chatAgentProviderId
                }
                val chatAgentModels = if (chatAgentProviders.isEmpty()) {
                    emptyList()
                } else {
                    mergeCustomModels(
                        builtIn = providerCatalog.chatAgentModelsForProvider(effectiveChatAgentProviderId),
                        customModels = customModels,
                        providerId = effectiveChatAgentProviderId,
                        role = ModelRole.CHAT_AGENT,
                    )
                }
                val defaultChatAgentModel =
                    providerCatalog.defaultChatAgentModelNameForProvider(effectiveChatAgentProviderId)
                val effectiveChatAgentModelName = when {
                    chatAgentProviderFellBack -> defaultChatAgentModel
                        ?: chatAgentModels.firstOrNull()?.id
                        ?: settings.chatAgentModelName
                    settings.chatAgentModelName.isNotBlank() -> settings.chatAgentModelName
                    else -> defaultChatAgentModel
                        ?: chatAgentModels.firstOrNull()?.id
                        ?: settings.chatAgentModelName
                }
                val chatAgentSupportedReasoningEfforts =
                    providerCatalog.supportedReasoningEfforts(
                        effectiveChatAgentProviderId,
                        effectiveChatAgentModelName,
                    ).takeIf { it.isNotEmpty() }
                        ?: chatAgentModels.firstOrNull { it.id == effectiveChatAgentModelName }
                            ?.supportedReasoningEfforts?.takeIf { it.isNotEmpty() }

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
                        stsReasoningEffort = settings.stsReasoningEffort,
                        summarizationReasoningEffort = settings.summarizationReasoningEffort,
                        chatAgentReasoningEffort = settings.chatAgentReasoningEffort,
                        // Null means neither the cache/built-in resolver nor the
                        // local list offers support for the selected model; keep
                        // the snapshot taken at selection time if it is unchanged.
                        stsSupportedReasoningEfforts = stsSupportedReasoningEfforts
                            ?: if (current.modelName == effectiveModelName) {
                                current.stsSupportedReasoningEfforts
                            } else {
                                emptySet()
                            },
                        summarizationSupportedReasoningEfforts = summarizationSupportedReasoningEfforts
                            ?: if (current.summarizationModelName == effectiveSummarizationModelName) {
                                current.summarizationSupportedReasoningEfforts
                            } else {
                                emptySet()
                            },
                        chatAgentSupportedReasoningEfforts = chatAgentSupportedReasoningEfforts
                            ?: if (current.chatAgentModelName == effectiveChatAgentModelName) {
                                current.chatAgentSupportedReasoningEfforts
                            } else {
                                emptySet()
                            },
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
                        chatContextMessageLimit = settings.chatContextMessageLimit?.takeIf { it > 0 },
                        availableChatSttProviders = chatSttProviders,
                        availableChatSttModels = chatSttModels,
                        availableChatTtsProviders = chatTtsProviders,
                        availableChatTtsModels = chatTtsModels,
                        availableChatAgentProviders = chatAgentProviders,
                        availableChatAgentModels = chatAgentModels,
                        hasOpenRouterApiKey = domainState.providerKeyStatus[AppSettings.OPENROUTER_PROVIDER_ID] == true,
                        hasChatAgentApiKey = domainState.providerKeyStatus[effectiveChatAgentProviderId] == true,
                        isReadyForChat = domainState.isReadyForChat,
                        customModels = customModels,
                        isLoading = false,
                    )
                }
                if (fellBack) {
                    toastManager.show(
                        message = "Saved provider or model is no longer available. Using default provider/model.",
                        type = ToastType.Info,
                    )
                }
            }
        }

        usageRepository?.let { repo ->
            viewModelScope.launch {
                repo.observeUsage().collect { usage ->
                    _uiState.update { current ->
                        current.copy(
                            usageByModel = usage,
                            statsProjection = projectStats(usage),
                        )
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
                        )
                    }
                    toastManager.show(
                        message = "Target language set to ${action.option.displayName}.",
                        type = ToastType.Success,
                    )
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
                        )
                    }
                    toastManager.show("Target language saved.", type = ToastType.Success)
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
                        )
                    }
                    toastManager.show(
                        message = "Native language set to ${action.option.displayName}.",
                        type = ToastType.Success,
                    )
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
                        )
                    }
                    toastManager.show("Native language saved.", type = ToastType.Success)
                }
            }

            is SettingsAction.SelectCefrLevel -> {
                viewModelScope.launch {
                    settingsRepository.updateCefrLevel(action.level)
                    _uiState.update {
                        it.copy(
                            validationError = null,
                        )
                    }
                    toastManager.show(
                        message = "CEFR level set to ${action.level.code}.",
                        type = ToastType.Success,
                    )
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
                val newStsSupportedReasoningEfforts = supportedEffortsFor(newModel, models)
                val needsStsReasoningEffortReset =
                    _uiState.value.stsReasoningEffort != ReasoningEffort.AUTO &&
                        _uiState.value.stsReasoningEffort !in newStsSupportedReasoningEfforts
                val newSummarizationSupportedReasoningEfforts =
                    supportedEffortsFor(newSummarizationModel, summarizationModels)
                val needsSummarizationReasoningEffortReset =
                    _uiState.value.summarizationReasoningEffort != ReasoningEffort.AUTO &&
                        _uiState.value.summarizationReasoningEffort !in newSummarizationSupportedReasoningEfforts
                viewModelScope.launch {
                    settingsRepository.updateProviderId(selectedId)
                    if (needsModelReset && newModel.isNotBlank()) {
                        settingsRepository.updateModelName(newModel)
                    }
                    if (needsSummarizationModelReset && newSummarizationModel.isNotBlank()) {
                        settingsRepository.updateSummarizationModelName(newSummarizationModel)
                    }
                    if (needsStsReasoningEffortReset) {
                        settingsRepository.updateStsReasoningEffort(ReasoningEffort.AUTO)
                    }
                    if (needsSummarizationReasoningEffortReset) {
                        settingsRepository.updateSummarizationReasoningEffort(ReasoningEffort.AUTO)
                    }
                    _uiState.update {
                        it.copy(
                            providerId = selectedId,
                            modelName = newModel,
                            summarizationModelName = newSummarizationModel,
                            stsReasoningEffort = if (needsStsReasoningEffortReset) {
                                ReasoningEffort.AUTO
                            } else {
                                it.stsReasoningEffort
                            },
                            summarizationReasoningEffort = if (needsSummarizationReasoningEffortReset) {
                                ReasoningEffort.AUTO
                            } else {
                                it.summarizationReasoningEffort
                            },
                            stsSupportedReasoningEfforts = newStsSupportedReasoningEfforts,
                            summarizationSupportedReasoningEfforts = newSummarizationSupportedReasoningEfforts,
                            availableModels = models,
                            availableSummarizationModels = summarizationModels,
                            showProviderPicker = false,
                            apiKeyDraft = if (switchedProvider) "" else it.apiKeyDraft,
                            isApiKeyVisible = if (switchedProvider) false else it.isApiKeyVisible,
                            validationError = null,
                        )
                    }
                    if (needsModelReset) {
                        toastManager.show(
                            message = "Provider updated. Model reset to $newModel.",
                            type = ToastType.Info,
                        )
                    } else {
                        toastManager.show("Provider updated.", type = ToastType.Success)
                    }
                }
            }

            SettingsAction.OpenModelPicker -> {
                openModelPicker(ModelRole.VOICE)
            }

            SettingsAction.DismissModelPicker -> {
                modelSearchJob?.cancel()
                _uiState.update { it.copy(showModelPicker = false, modelSearchQuery = "", modelSearchResults = emptyList(), isSearchingModels = false) }
            }

            is SettingsAction.SelectModel -> {
                val selected = action.modelName.trim()
                if (selected.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showModelPicker = false,
                            validationError = "Model name cannot be blank.",
                        )
                    }
                    return
                }
                if (!isModelAllowedForRole(_uiState.value, ModelRole.VOICE, selected)) {
                    _uiState.update {
                        it.copy(
                            showModelPicker = false,
                            validationError = "Selected model is not a supported voice model.",
                        )
                    }
                    return
                }
                val supported = supportedEffortsForSelection(
                    modelId = selected,
                    localOptions = _uiState.value.availableModels,
                    state = _uiState.value,
                )
                val needsEffortReset =
                    _uiState.value.stsReasoningEffort != ReasoningEffort.AUTO &&
                        _uiState.value.stsReasoningEffort !in supported
                viewModelScope.launch {
                    settingsRepository.updateModelName(selected)
                    if (needsEffortReset) {
                        settingsRepository.updateStsReasoningEffort(ReasoningEffort.AUTO)
                    }
                    _uiState.update {
                        it.copy(
                            modelName = selected,
                            stsSupportedReasoningEfforts = supported,
                            stsReasoningEffort = if (needsEffortReset) {
                                ReasoningEffort.AUTO
                            } else {
                                it.stsReasoningEffort
                            },
                            showModelPicker = false,
                            modelSearchQuery = "",
                            modelSearchResults = emptyList(),
                            validationError = null,
                        )
                    }
                    toastManager.show("Model name saved.", type = ToastType.Success)
                }
            }

            SettingsAction.OpenSummarizationModelPicker -> {
                openModelPicker(ModelRole.SUMMARIZATION)
            }

            SettingsAction.DismissSummarizationModelPicker -> {
                modelSearchJob?.cancel()
                _uiState.update { it.copy(showSummarizationModelPicker = false, modelSearchQuery = "", modelSearchResults = emptyList(), isSearchingModels = false) }
            }

            is SettingsAction.SelectSummarizationModel -> {
                val selected = action.modelName.trim()
                if (selected.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showSummarizationModelPicker = false,
                            validationError = "Summarization model name cannot be blank.",
                        )
                    }
                    return
                }
                if (!isModelAllowedForRole(_uiState.value, ModelRole.SUMMARIZATION, selected)) {
                    _uiState.update {
                        it.copy(
                            showSummarizationModelPicker = false,
                            validationError = "Selected model is not a supported summarization model.",
                        )
                    }
                    return
                }
                val supported = supportedEffortsForSelection(
                    modelId = selected,
                    localOptions = _uiState.value.availableSummarizationModels,
                    state = _uiState.value,
                )
                val needsEffortReset =
                    _uiState.value.summarizationReasoningEffort != ReasoningEffort.AUTO &&
                        _uiState.value.summarizationReasoningEffort !in supported
                viewModelScope.launch {
                    settingsRepository.updateSummarizationModelName(selected)
                    if (needsEffortReset) {
                        settingsRepository.updateSummarizationReasoningEffort(ReasoningEffort.AUTO)
                    }
                    _uiState.update {
                        it.copy(
                            summarizationModelName = selected,
                            summarizationSupportedReasoningEfforts = supported,
                            summarizationReasoningEffort = if (needsEffortReset) {
                                ReasoningEffort.AUTO
                            } else {
                                it.summarizationReasoningEffort
                            },
                            showSummarizationModelPicker = false,
                            modelSearchQuery = "",
                            modelSearchResults = emptyList(),
                            validationError = null,
                        )
                    }
                    toastManager.show("Summarization model saved.", type = ToastType.Success)
                }
            }

            SettingsAction.OpenStsReasoningEffortPicker -> {
                if (_uiState.value.stsSupportedReasoningEfforts.isNotEmpty()) {
                    _uiState.update { it.copy(showStsReasoningEffortPicker = true) }
                }
            }

            SettingsAction.DismissStsReasoningEffortPicker -> {
                _uiState.update { it.copy(showStsReasoningEffortPicker = false) }
            }

            is SettingsAction.SelectStsReasoningEffort -> {
                val effort = action.effort
                if (effort != ReasoningEffort.AUTO &&
                    effort !in _uiState.value.stsSupportedReasoningEfforts
                ) {
                    _uiState.update { it.copy(showStsReasoningEffortPicker = false) }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateStsReasoningEffort(effort)
                    _uiState.update {
                        it.copy(
                            stsReasoningEffort = effort,
                            showStsReasoningEffortPicker = false,
                            validationError = null,
                        )
                    }
                }
            }

            SettingsAction.OpenSummarizationReasoningEffortPicker -> {
                if (_uiState.value.summarizationSupportedReasoningEfforts.isNotEmpty()) {
                    _uiState.update { it.copy(showSummarizationReasoningEffortPicker = true) }
                }
            }

            SettingsAction.DismissSummarizationReasoningEffortPicker -> {
                _uiState.update { it.copy(showSummarizationReasoningEffortPicker = false) }
            }

            is SettingsAction.SelectSummarizationReasoningEffort -> {
                val effort = action.effort
                if (effort != ReasoningEffort.AUTO &&
                    effort !in _uiState.value.summarizationSupportedReasoningEfforts
                ) {
                    _uiState.update { it.copy(showSummarizationReasoningEffortPicker = false) }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateSummarizationReasoningEffort(effort)
                    _uiState.update {
                        it.copy(
                            summarizationReasoningEffort = effort,
                            showSummarizationReasoningEffortPicker = false,
                            validationError = null,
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
                        )
                    }
                    toastManager.show("API key saved securely.", type = ToastType.Success)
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
                        )
                    }
                    toastManager.show("API key cleared.", type = ToastType.Success)
                    _events.trySend(SettingsEvent.Feedback("API key cleared."))
                }
            }

            SettingsAction.OpenChatSttModelPicker -> {
                openModelPicker(ModelRole.CHAT_STT)
            }

            SettingsAction.DismissChatSttModelPicker -> {
                modelSearchJob?.cancel()
                _uiState.update { it.copy(showChatSttModelPicker = false, modelSearchQuery = "", modelSearchResults = emptyList(), isSearchingModels = false) }
            }

            is SettingsAction.SelectChatSttModel -> {
                val selected = action.modelName.trim()
                if (selected.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showChatSttModelPicker = false,
                            validationError = "Chat STT model name cannot be blank.",
                        )
                    }
                    return
                }
                if (!isModelAllowedForRole(_uiState.value, ModelRole.CHAT_STT, selected)) {
                    _uiState.update {
                        it.copy(
                            showChatSttModelPicker = false,
                            validationError = "Selected model is not a supported Chat STT model.",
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
                            modelSearchQuery = "",
                            modelSearchResults = emptyList(),
                            validationError = null,
                        )
                    }
                    toastManager.show("Chat STT model saved.", type = ToastType.Success)
                }
            }

            SettingsAction.OpenChatTtsModelPicker -> {
                openModelPicker(ModelRole.CHAT_TTS)
            }

            SettingsAction.DismissChatTtsModelPicker -> {
                modelSearchJob?.cancel()
                _uiState.update { it.copy(showChatTtsModelPicker = false, modelSearchQuery = "", modelSearchResults = emptyList(), isSearchingModels = false) }
            }

            is SettingsAction.SelectChatTtsModel -> {
                val selected = action.modelName.trim()
                if (selected.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showChatTtsModelPicker = false,
                            validationError = "Chat TTS model name cannot be blank.",
                        )
                    }
                    return
                }
                if (!isModelAllowedForRole(_uiState.value, ModelRole.CHAT_TTS, selected)) {
                    _uiState.update {
                        it.copy(
                            showChatTtsModelPicker = false,
                            validationError = "Selected model is not a supported Chat TTS model.",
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
                            modelSearchQuery = "",
                            modelSearchResults = emptyList(),
                            validationError = null,
                        )
                    }
                    toastManager.show("Chat TTS model saved.", type = ToastType.Success)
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
                        )
                    }
                    toastManager.show("Chat TTS Voice ID saved.", type = ToastType.Success)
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
                val newSupportedReasoningEfforts = supportedEffortsFor(newModel, models)
                val needsReasoningEffortReset =
                    _uiState.value.chatAgentReasoningEffort != ReasoningEffort.AUTO &&
                        _uiState.value.chatAgentReasoningEffort !in newSupportedReasoningEfforts
                viewModelScope.launch {
                    settingsRepository.updateChatAgentProviderId(selectedId)
                    if (needsModelReset && newModel.isNotBlank()) {
                        settingsRepository.updateChatAgentModelName(newModel)
                    }
                    if (needsReasoningEffortReset) {
                        settingsRepository.updateChatAgentReasoningEffort(ReasoningEffort.AUTO)
                    }
                    _uiState.update {
                        it.copy(
                            chatAgentProviderId = selectedId,
                            chatAgentModelName = newModel,
                            chatAgentReasoningEffort = if (needsReasoningEffortReset) {
                                ReasoningEffort.AUTO
                            } else {
                                it.chatAgentReasoningEffort
                            },
                            chatAgentSupportedReasoningEfforts = newSupportedReasoningEfforts,
                            availableChatAgentModels = models,
                            showChatAgentProviderPicker = false,
                            chatAgentApiKeyDraft = if (switchedProvider) "" else it.chatAgentApiKeyDraft,
                            isChatAgentApiKeyVisible = if (switchedProvider) false else it.isChatAgentApiKeyVisible,
                            validationError = null,
                        )
                    }
                    if (needsModelReset) {
                        toastManager.show(
                            message = "Chat Agent provider updated. Model reset to $newModel.",
                            type = ToastType.Info,
                        )
                    } else {
                        toastManager.show("Chat Agent provider updated.", type = ToastType.Success)
                    }
                }
            }

            SettingsAction.OpenChatAgentModelPicker -> {
                openModelPicker(ModelRole.CHAT_AGENT)
            }

            SettingsAction.DismissChatAgentModelPicker -> {
                modelSearchJob?.cancel()
                _uiState.update { it.copy(showChatAgentModelPicker = false, modelSearchQuery = "", modelSearchResults = emptyList(), isSearchingModels = false) }
            }

            is SettingsAction.SelectChatAgentModel -> {
                val selected = action.modelName.trim()
                if (selected.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            showChatAgentModelPicker = false,
                            validationError = "Chat Agent model name cannot be blank.",
                        )
                    }
                    return
                }
                if (!isModelAllowedForRole(_uiState.value, ModelRole.CHAT_AGENT, selected)) {
                    _uiState.update {
                        it.copy(
                            showChatAgentModelPicker = false,
                            validationError = "Selected model is not a supported Chat Agent model.",
                        )
                    }
                    return
                }
                val supported = supportedEffortsForSelection(
                    modelId = selected,
                    localOptions = _uiState.value.availableChatAgentModels,
                    state = _uiState.value,
                )
                val needsEffortReset =
                    _uiState.value.chatAgentReasoningEffort != ReasoningEffort.AUTO &&
                        _uiState.value.chatAgentReasoningEffort !in supported
                viewModelScope.launch {
                    settingsRepository.updateChatAgentModelName(selected)
                    if (needsEffortReset) {
                        settingsRepository.updateChatAgentReasoningEffort(ReasoningEffort.AUTO)
                    }
                    _uiState.update {
                        it.copy(
                            chatAgentModelName = selected,
                            chatAgentSupportedReasoningEfforts = supported,
                            chatAgentReasoningEffort = if (needsEffortReset) {
                                ReasoningEffort.AUTO
                            } else {
                                it.chatAgentReasoningEffort
                            },
                            showChatAgentModelPicker = false,
                            modelSearchQuery = "",
                            modelSearchResults = emptyList(),
                            validationError = null,
                        )
                    }
                    toastManager.show("Chat Agent model saved.", type = ToastType.Success)
                }
            }

            SettingsAction.OpenChatAgentReasoningEffortPicker -> {
                if (_uiState.value.chatAgentSupportedReasoningEfforts.isNotEmpty()) {
                    _uiState.update { it.copy(showChatAgentReasoningEffortPicker = true) }
                }
            }

            SettingsAction.DismissChatAgentReasoningEffortPicker -> {
                _uiState.update { it.copy(showChatAgentReasoningEffortPicker = false) }
            }

            is SettingsAction.SelectChatAgentReasoningEffort -> {
                val effort = action.effort
                if (effort != ReasoningEffort.AUTO &&
                    effort !in _uiState.value.chatAgentSupportedReasoningEfforts
                ) {
                    _uiState.update { it.copy(showChatAgentReasoningEffortPicker = false) }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateChatAgentReasoningEffort(effort)
                    _uiState.update {
                        it.copy(
                            chatAgentReasoningEffort = effort,
                            showChatAgentReasoningEffortPicker = false,
                            validationError = null,
                        )
                    }
                }
            }

            is SettingsAction.ToggleChatAutoPlayReplies -> {
                viewModelScope.launch {
                    settingsRepository.updateChatAutoPlayReplies(action.enabled)
                }
            }

            SettingsAction.OpenChatContextMessageLimitPicker -> {
                _uiState.update { it.copy(showChatContextMessageLimitPicker = true) }
            }

            SettingsAction.DismissChatContextMessageLimitPicker -> {
                _uiState.update { it.copy(showChatContextMessageLimitPicker = false) }
            }

            is SettingsAction.SelectChatContextMessageLimit -> {
                val limit = action.limit?.takeIf { it > 0 }
                viewModelScope.launch {
                    settingsRepository.updateChatContextMessageLimit(limit)
                    _uiState.update {
                        it.copy(
                            chatContextMessageLimit = limit,
                            showChatContextMessageLimitPicker = false,
                            validationError = null,
                        )
                    }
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
                        )
                    }
                    toastManager.show("OpenRouter API key saved securely.", type = ToastType.Success)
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
                        )
                    }
                    toastManager.show("OpenRouter API key cleared.", type = ToastType.Success)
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
                        )
                    }
                    toastManager.show("Chat Agent API key saved securely.", type = ToastType.Success)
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
                        )
                    }
                    toastManager.show("Chat Agent API key cleared.", type = ToastType.Success)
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

            is SettingsAction.UpdateModelSearchQuery -> {
                _uiState.update { it.copy(modelSearchQuery = action.query) }
                runModelSearch(role = action.role, query = action.query)
            }

            is SettingsAction.OpenAddCustomModelDialog -> {
                _uiState.update {
                    it.copy(
                        customModelDialogRole = action.role,
                        customModelIdDraft = "",
                        customModelNameDraft = "",
                        customModelInputRateDraft = "",
                        customModelOutputRateDraft = "",
                        customModelPerMinuteRateDraft = "",
                        customModelPer1KCharsRateDraft = "",
                        validationError = null,
                    )
                }
            }

            SettingsAction.DismissAddCustomModelDialog -> {
                _uiState.update { it.copy(customModelDialogRole = null) }
            }

            is SettingsAction.UpdateCustomModelIdDraft -> {
                _uiState.update { it.copy(customModelIdDraft = action.value, validationError = null) }
            }

            is SettingsAction.UpdateCustomModelNameDraft -> {
                _uiState.update { it.copy(customModelNameDraft = action.value) }
            }

            is SettingsAction.UpdateCustomModelInputRateDraft -> {
                _uiState.update { it.copy(customModelInputRateDraft = action.value) }
            }

            is SettingsAction.UpdateCustomModelOutputRateDraft -> {
                _uiState.update { it.copy(customModelOutputRateDraft = action.value) }
            }

            is SettingsAction.UpdateCustomModelPerMinuteRateDraft -> {
                _uiState.update { it.copy(customModelPerMinuteRateDraft = action.value) }
            }

            is SettingsAction.UpdateCustomModelPer1KCharsRateDraft -> {
                _uiState.update { it.copy(customModelPer1KCharsRateDraft = action.value) }
            }

            SettingsAction.SaveCustomModel -> {
                val state = _uiState.value
                val role = state.customModelDialogRole ?: return
                val id = state.customModelIdDraft.trim()
                if (id.isEmpty()) {
                    _uiState.update { it.copy(validationError = "Custom model ID cannot be blank.") }
                    return
                }
                val providerId = providerIdForRole(state, role)
                val pricing = ModelPricing(
                    inputUsdPer1M = parseOptionalRate(state.customModelInputRateDraft),
                    outputUsdPer1M = parseOptionalRate(state.customModelOutputRateDraft),
                    perMinuteUsd = parseOptionalRate(state.customModelPerMinuteRateDraft),
                    per1KCharsUsd = parseOptionalRate(state.customModelPer1KCharsRateDraft),
                ).takeIf { it.hasAnyRate }
                val customModel = CustomModel(
                    id = id,
                    displayName = state.customModelNameDraft.trim().ifEmpty { id },
                    providerId = providerId,
                    role = role,
                    pricing = pricing,
                )
                viewModelScope.launch {
                    settingsRepository.saveCustomModel(customModel)
                    // Custom models report no reasoning support, so selecting one
                    // resets that role's effort to Auto.
                    when (role) {
                        ModelRole.VOICE -> {
                            settingsRepository.updateModelName(id)
                            settingsRepository.updateStsReasoningEffort(ReasoningEffort.AUTO)
                        }
                        ModelRole.SUMMARIZATION -> {
                            settingsRepository.updateSummarizationModelName(id)
                            settingsRepository.updateSummarizationReasoningEffort(ReasoningEffort.AUTO)
                        }
                        ModelRole.CHAT_STT -> settingsRepository.updateChatSttModelName(id)
                        ModelRole.CHAT_TTS -> settingsRepository.updateChatTtsModelName(id)
                        ModelRole.CHAT_AGENT -> {
                            settingsRepository.updateChatAgentModelName(id)
                            settingsRepository.updateChatAgentReasoningEffort(ReasoningEffort.AUTO)
                        }
                    }
                    _uiState.update {
                        it.copy(
                            stsReasoningEffort = if (role == ModelRole.VOICE) {
                                ReasoningEffort.AUTO
                            } else {
                                it.stsReasoningEffort
                            },
                            stsSupportedReasoningEfforts = if (role == ModelRole.VOICE) {
                                emptySet()
                            } else {
                                it.stsSupportedReasoningEfforts
                            },
                            summarizationReasoningEffort = if (role == ModelRole.SUMMARIZATION) {
                                ReasoningEffort.AUTO
                            } else {
                                it.summarizationReasoningEffort
                            },
                            summarizationSupportedReasoningEfforts = if (role == ModelRole.SUMMARIZATION) {
                                emptySet()
                            } else {
                                it.summarizationSupportedReasoningEfforts
                            },
                            chatAgentReasoningEffort = if (role == ModelRole.CHAT_AGENT) {
                                ReasoningEffort.AUTO
                            } else {
                                it.chatAgentReasoningEffort
                            },
                            chatAgentSupportedReasoningEfforts = if (role == ModelRole.CHAT_AGENT) {
                                emptySet()
                            } else {
                                it.chatAgentSupportedReasoningEfforts
                            },
                            customModelDialogRole = null,
                            showModelPicker = false,
                            showSummarizationModelPicker = false,
                            showChatSttModelPicker = false,
                            showChatTtsModelPicker = false,
                            showChatAgentModelPicker = false,
                            modelSearchQuery = "",
                            modelSearchResults = emptyList(),
                            validationError = null,
                        )
                    }
                    toastManager.show("Custom model saved.", type = ToastType.Success)
                }
            }

            is SettingsAction.DeleteCustomModel -> {
                viewModelScope.launch {
                    settingsRepository.deleteCustomModel(
                        providerId = action.providerId,
                        role = action.role,
                        modelId = action.modelId,
                    )
                    toastManager.show("Custom model deleted.", type = ToastType.Success)
                }
            }
        }
    }

    private fun openModelPicker(role: ModelRole) {
        modelSearchJob?.cancel()
        _uiState.update {
            it.copy(
                showModelPicker = role == ModelRole.VOICE,
                showSummarizationModelPicker = role == ModelRole.SUMMARIZATION,
                showChatSttModelPicker = role == ModelRole.CHAT_STT,
                showChatTtsModelPicker = role == ModelRole.CHAT_TTS,
                showChatAgentModelPicker = role == ModelRole.CHAT_AGENT,
                showStsReasoningEffortPicker = false,
                showSummarizationReasoningEffortPicker = false,
                showChatAgentReasoningEffortPicker = false,
                modelSearchQuery = "",
                modelSearchResults = emptyList(),
                isSearchingModels = false,
            )
        }
        runModelSearch(role = role, query = "")
    }

    private fun supportedEffortsFor(
        modelId: String,
        options: List<ProviderModelOption>,
    ): Set<ReasoningEffort> =
        options.firstOrNull { it.id == modelId }?.supportedReasoningEfforts.orEmpty()

    /**
     * Resolves supported efforts for a model picked in the model picker:
     * search results win (they carry fresh catalog metadata, including for
     * searched models absent from the local list), then the available
     * local/custom list; unknown models report no support.
     */
    private fun supportedEffortsForSelection(
        modelId: String,
        localOptions: List<ProviderModelOption>,
        state: SettingsUiState,
    ): Set<ReasoningEffort> {
        val searched = state.modelSearchResults.firstOrNull { it.id == modelId }
        if (searched != null) return searched.supportedReasoningEfforts
        return supportedEffortsFor(modelId, localOptions)
    }

    /**
     * Whether [modelId] may be selected for [role]: it must be in the role's
     * available (built-in, custom-merged) list, be a custom model for that
     * role/provider, or appear in the current filtered search results for
     * that same role/provider. Anything else is rejected so incompatible
     * models (e.g. a text LLM as voice model) are never persisted.
     */
    private fun isModelAllowedForRole(
        state: SettingsUiState,
        role: ModelRole,
        modelId: String,
    ): Boolean {
        val available = when (role) {
            ModelRole.VOICE -> state.availableModels
            ModelRole.SUMMARIZATION -> state.availableSummarizationModels
            ModelRole.CHAT_STT -> state.availableChatSttModels
            ModelRole.CHAT_TTS -> state.availableChatTtsModels
            ModelRole.CHAT_AGENT -> state.availableChatAgentModels
        }
        if (available.any { it.id == modelId }) return true
        val providerId = providerIdForRole(state, role)
        if (state.customModels.any {
                it.role == role && it.providerId == providerId && it.id == modelId
            }
        ) {
            return true
        }
        return modelSearchRole == role &&
            modelSearchProviderId == providerId &&
            state.modelSearchResults.any { it.id == modelId }
    }

    private fun runModelSearch(role: ModelRole, query: String) {
        modelSearchJob?.cancel()
        val state = _uiState.value
        val providerId = providerIdForRole(state, role)
        modelSearchRole = role
        modelSearchProviderId = providerId
        modelSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingModels = true) }
            val result = providerCatalog.searchModels(
                providerId = providerId,
                role = role,
                query = query,
            )
            val remote = result.getOrDefault(emptyList())
            val merged = mergeCustomModels(
                builtIn = remote,
                customModels = _uiState.value.customModels,
                providerId = providerId,
                role = role,
                query = query,
            )
            _uiState.update {
                it.copy(
                    modelSearchResults = merged,
                    isSearchingModels = false,
                )
            }
        }
    }

    private fun providerIdForRole(state: SettingsUiState, role: ModelRole): String =
        when (role) {
            ModelRole.VOICE, ModelRole.SUMMARIZATION -> state.providerId
            ModelRole.CHAT_STT -> state.chatSttProviderId
            ModelRole.CHAT_TTS -> state.chatTtsProviderId
            ModelRole.CHAT_AGENT -> state.chatAgentProviderId
        }

    private fun parseOptionalRate(raw: String): Double? {
        val value = raw.trim().toDoubleOrNull() ?: return null
        return if (value.isFinite() && value >= 0.0) value else null
    }

    private fun mergeCustomModels(
        builtIn: List<ProviderModelOption>,
        customModels: List<CustomModel>,
        providerId: String,
        role: ModelRole,
        query: String = "",
    ): List<ProviderModelOption> {
        val normalizedQuery = query.trim().lowercase()
        val matchingCustom = customModels
            .filter { it.providerId == providerId && it.role == role }
            .filter {
                normalizedQuery.isEmpty() ||
                    it.id.lowercase().contains(normalizedQuery) ||
                    it.displayName.lowercase().contains(normalizedQuery)
            }
            .map {
                ProviderModelOption(
                    id = it.id,
                    displayName = it.displayName,
                    pricing = it.pricing,
                    isCustom = true,
                )
            }
        val merged = linkedMapOf<String, ProviderModelOption>()
        matchingCustom.forEach { merged[it.id] = it }
        builtIn.forEach { option ->
            if (!merged.containsKey(option.id)) {
                merged[option.id] = option
            }
        }
        return merged.values.toList()
    }

    private fun projectStats(usage: List<CategoryModelUsage>): SettingsStatsProjection {
        val stsEntries = usage.filter { it.category == UsageCategory.STS }
        val summarizationEntries = usage.filter { it.category == UsageCategory.SUMMARIZATION }
        val sttEntries = usage.filter { it.category == UsageCategory.STT }
        val ttsEntries = usage.filter { it.category == UsageCategory.TTS }
        val chatAgentEntries = usage.filter { it.category == UsageCategory.CHAT_AGENT }
        val llmEntries = summarizationEntries + chatAgentEntries
        val liveEntries = stsEntries + summarizationEntries
        val chatEntries = sttEntries + ttsEntries + chatAgentEntries

        return SettingsStatsProjection(
            liveStsRows = stsEntries.map { toRow(it.modelName, it.category, it.daily, it.monthly, it.total) },
            liveSummarizationRows = summarizationEntries.map { toRow(it.modelName, it.category, it.daily, it.monthly, it.total) },
            chatSttRows = sttEntries.map { toRow(it.modelName, it.category, it.daily, it.monthly, it.total) },
            chatTtsRows = ttsEntries.map { toRow(it.modelName, it.category, it.daily, it.monthly, it.total) },
            chatAgentRows = chatAgentEntries.map { toRow(it.modelName, it.category, it.daily, it.monthly, it.total) },
            totalStsRow = aggregateRow("STS", UsageCategory.STS, stsEntries),
            totalTtsRow = aggregateRow("TTS", UsageCategory.TTS, ttsEntries),
            totalSttRow = aggregateRow("STT", UsageCategory.STT, sttEntries),
            totalLlmRow = aggregateRow("LLM", UsageCategory.CHAT_AGENT, llmEntries),
            liveAccumulatedCosts = formatAccumulatedCosts(liveEntries),
            chatAccumulatedCosts = formatAccumulatedCosts(chatEntries),
            totalAccumulatedCosts = formatAccumulatedCosts(liveEntries + chatEntries),
        )
    }

    private fun formatAccumulatedCosts(entries: List<CategoryModelUsage>): AccumulatedCosts? {
        if (entries.isEmpty()) return null
        return AccumulatedCosts(
            today = formatUsdCost(entries.sumOf { it.daily.costUsd }),
            month = formatUsdCost(entries.sumOf { it.monthly.costUsd }),
            total = formatUsdCost(entries.sumOf { it.total.costUsd }),
        )
    }

    private fun aggregateRow(
        label: String,
        category: UsageCategory,
        entries: List<CategoryModelUsage>,
    ): StatsModelRow? {
        if (entries.isEmpty()) return null
        val daily = entries.fold(UsageMetrics()) { acc, e -> acc + e.daily }
        val monthly = entries.fold(UsageMetrics()) { acc, e -> acc + e.monthly }
        val total = entries.fold(UsageMetrics()) { acc, e -> acc + e.total }
        return toRow(label, category, daily, monthly, total)
    }

    private fun toRow(
        label: String,
        category: UsageCategory,
        daily: UsageMetrics,
        monthly: UsageMetrics,
        total: UsageMetrics,
    ): StatsModelRow = StatsModelRow(
        label = label,
        today = toCell(category, daily),
        month = toCell(category, monthly),
        total = toCell(category, total),
    )

    private fun toCell(category: UsageCategory, metrics: UsageMetrics): UsageCellProjection {
        val units = when (category) {
            UsageCategory.STS -> {
                if (metrics.totalTokens > 0L && metrics.seconds > 0L) {
                    "${formatUsageDuration(metrics.seconds)} · ${formatCompactCount(metrics.totalTokens)} tok"
                } else if (metrics.totalTokens > 0L) {
                    "${formatCompactCount(metrics.totalTokens)} tok"
                } else {
                    formatUsageDuration(metrics.seconds)
                }
            }
            UsageCategory.STT -> formatUsageDuration(metrics.seconds)
            UsageCategory.TTS -> "${formatCompactCount(metrics.characters)} chars"
            UsageCategory.SUMMARIZATION,
            UsageCategory.CHAT_AGENT,
            -> "${formatCompactCount(metrics.totalTokens)} tok"
        }
        return UsageCellProjection(
            primaryUnits = units,
            costUsd = formatUsdCost(metrics.costUsd),
        )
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
                    )
                }
                toastManager.show("Additional system prompt updated.", type = ToastType.Success)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(validationError = "Could not update the additional system prompt.")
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
                    )
                }
                toastManager.show("Summarization prompt updated.", type = ToastType.Success)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(validationError = "Could not update the summarization prompt.")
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
                    )
                }
                toastManager.show("Chat additional system prompt updated.", type = ToastType.Success)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(validationError = "Could not update the Chat additional system prompt.")
                }
            } finally {
                _uiState.update { it.copy(isSavingChatAdditionalSystemPrompt = false) }
            }
        }
    }
}
