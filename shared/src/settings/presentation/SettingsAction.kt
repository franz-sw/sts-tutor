package de.franzsw.ststutor.settings.presentation

import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.LanguageOption

sealed interface SettingsAction {
    data class SelectTargetLanguagePreset(val option: LanguageOption) : SettingsAction
    data object SelectCustomTargetLanguage : SettingsAction
    data class UpdateTargetLanguageDraft(val value: String) : SettingsAction
    data object SaveCustomTargetLanguage : SettingsAction

    data class SelectUserLanguagePreset(val option: LanguageOption) : SettingsAction
    data object SelectCustomUserLanguage : SettingsAction
    data class UpdateUserLanguageDraft(val value: String) : SettingsAction
    data object SaveCustomUserLanguage : SettingsAction

    data class SelectCefrLevel(val level: CefrLevel) : SettingsAction

    data object OpenProviderPicker : SettingsAction
    data object DismissProviderPicker : SettingsAction
    data class SelectProvider(val providerId: String) : SettingsAction

    data object OpenModelPicker : SettingsAction
    data object DismissModelPicker : SettingsAction
    data class SelectModel(val modelName: String) : SettingsAction

    data object OpenSummarizationModelPicker : SettingsAction
    data object DismissSummarizationModelPicker : SettingsAction
    data class SelectSummarizationModel(val modelName: String) : SettingsAction

    data class UpdateAdditionalSystemPromptDraft(val value: String) : SettingsAction
    data object SaveAdditionalSystemPrompt : SettingsAction
    data object ResetAdditionalSystemPrompt : SettingsAction
    data object ClearAdditionalSystemPrompt : SettingsAction
    data class SelectPromptHistoryEntry(val id: String) : SettingsAction
    data class DeletePromptHistoryEntry(val id: String) : SettingsAction

    data class UpdateApiKeyDraft(val value: String) : SettingsAction
    data object ToggleApiKeyVisibility : SettingsAction
    data object SaveApiKey : SettingsAction
    data object RequestClearApiKey : SettingsAction
    data object DismissClearApiKeyDialog : SettingsAction
    data object ConfirmClearApiKey : SettingsAction

    data object DismissFeedback : SettingsAction
}
