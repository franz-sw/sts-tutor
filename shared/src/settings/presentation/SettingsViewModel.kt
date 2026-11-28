package de.franzsw.ststutor.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.franzsw.ststutor.settings.domain.LanguagePresets
import de.franzsw.ststutor.settings.domain.SettingsRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settingsState.collect { domainState ->
                val settings = domainState.settings
                _uiState.update { current ->
                    val targetChanged = current.isLoading || current.targetLanguage != settings.targetLanguage
                    val userChanged = current.isLoading || current.userLanguage != settings.userLanguage
                    val providerChanged = current.isLoading || current.providerId != settings.providerId
                    val modelChanged = current.isLoading || current.modelName != settings.modelName

                    current.copy(
                        targetLanguage = settings.targetLanguage,
                        userLanguage = settings.userLanguage,
                        targetLanguageDraft = if (targetChanged) settings.targetLanguage else current.targetLanguageDraft,
                        userLanguageDraft = if (userChanged) settings.userLanguage else current.userLanguageDraft,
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
                        providerId = settings.providerId,
                        providerIdDraft = if (providerChanged) settings.providerId else current.providerIdDraft,
                        modelName = settings.modelName,
                        modelNameDraft = if (modelChanged) settings.modelName else current.modelNameDraft,
                        hasApiKey = domainState.hasApiKey,
                        isReadyForSession = domainState.isReadyForSession,
                        isLoading = false,
                    )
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

            is SettingsAction.UpdateProviderIdDraft -> {
                _uiState.update {
                    it.copy(
                        providerIdDraft = action.value,
                        validationError = null,
                    )
                }
            }

            SettingsAction.SaveProviderId -> {
                val draft = _uiState.value.providerIdDraft.trim()
                if (draft.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            validationError = "Provider ID cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateProviderId(draft)
                    _uiState.update {
                        it.copy(
                            providerIdDraft = draft,
                            validationError = null,
                            statusMessage = "Provider updated.",
                        )
                    }
                }
            }

            is SettingsAction.UpdateModelNameDraft -> {
                _uiState.update {
                    it.copy(
                        modelNameDraft = action.value,
                        validationError = null,
                    )
                }
            }

            SettingsAction.SaveModelName -> {
                val draft = _uiState.value.modelNameDraft.trim()
                if (draft.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            validationError = "Model name cannot be blank.",
                            statusMessage = null,
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    settingsRepository.updateModelName(draft)
                    _uiState.update {
                        it.copy(
                            modelNameDraft = draft,
                            validationError = null,
                            statusMessage = "Model name saved.",
                        )
                    }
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
        }
    }
}
