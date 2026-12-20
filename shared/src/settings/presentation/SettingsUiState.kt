package de.franzsw.ststutor.settings.presentation

import de.franzsw.ststutor.core.usage.domain.ModelUsage
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.PromptHistoryEntry
import de.franzsw.ststutor.settings.domain.ProviderModelOption
import de.franzsw.ststutor.settings.domain.ProviderOption

data class SettingsUiState(
    val targetLanguage: String = AppSettings.DEFAULT_TARGET_LANGUAGE,
    val userLanguage: String = AppSettings.DEFAULT_USER_LANGUAGE,
    val targetLanguageDraft: String = AppSettings.DEFAULT_TARGET_LANGUAGE,
    val userLanguageDraft: String = AppSettings.DEFAULT_USER_LANGUAGE,
    val isCustomTargetLanguageSelected: Boolean = false,
    val isCustomUserLanguageSelected: Boolean = false,
    val cefrLevel: CefrLevel = CefrLevel.B1,
    val providerId: String = AppSettings.DEFAULT_PROVIDER_ID,
    val modelName: String = AppSettings.DEFAULT_MODEL_NAME,
    val summarizationModelName: String = AppSettings.DEFAULT_SUMMARIZATION_MODEL_NAME,
    val availableProviders: List<ProviderOption> = emptyList(),
    val availableModels: List<ProviderModelOption> = emptyList(),
    val availableSummarizationModels: List<ProviderModelOption> = emptyList(),
    val providerKeyStatus: Map<String, Boolean> = emptyMap(),
    val hasApiKey: Boolean = false,
    val isReadyForSession: Boolean = false,
    val apiKeyDraft: String = "",
    val isApiKeyVisible: Boolean = false,
    val showProviderPicker: Boolean = false,
    val showModelPicker: Boolean = false,
    val showSummarizationModelPicker: Boolean = false,
    val showClearApiKeyDialog: Boolean = false,
    val validationError: String? = null,
    val statusMessage: String? = null,
    val isSaving: Boolean = false,
    val isLoading: Boolean = true,
    val usageByModel: List<ModelUsage> = emptyList(),
    val additionalSystemPrompt: String = AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT,
    val additionalSystemPromptDraft: String = AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT,
    val isSavingAdditionalSystemPrompt: Boolean = false,
    val promptHistory: List<PromptHistoryEntry> = emptyList(),
)
