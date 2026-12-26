package de.franzsw.ststutor.settings.presentation

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.LanguageOption
import de.franzsw.ststutor.settings.domain.ModelRole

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

    data object OpenStsReasoningEffortPicker : SettingsAction
    data object DismissStsReasoningEffortPicker : SettingsAction
    data class SelectStsReasoningEffort(val effort: ReasoningEffort) : SettingsAction

    data object OpenSummarizationReasoningEffortPicker : SettingsAction
    data object DismissSummarizationReasoningEffortPicker : SettingsAction
    data class SelectSummarizationReasoningEffort(val effort: ReasoningEffort) : SettingsAction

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

    data object OpenChatSttModelPicker : SettingsAction
    data object DismissChatSttModelPicker : SettingsAction
    data class SelectChatSttModel(val modelName: String) : SettingsAction

    data object OpenChatTtsModelPicker : SettingsAction
    data object DismissChatTtsModelPicker : SettingsAction
    data class SelectChatTtsModel(val modelName: String) : SettingsAction

    data class UpdateChatTtsVoiceIdDraft(val value: String) : SettingsAction
    data object SaveChatTtsVoiceId : SettingsAction

    data object OpenChatAgentProviderPicker : SettingsAction
    data object DismissChatAgentProviderPicker : SettingsAction
    data class SelectChatAgentProvider(val providerId: String) : SettingsAction

    data object OpenChatAgentModelPicker : SettingsAction
    data object DismissChatAgentModelPicker : SettingsAction
    data class SelectChatAgentModel(val modelName: String) : SettingsAction

    data object OpenChatAgentReasoningEffortPicker : SettingsAction
    data object DismissChatAgentReasoningEffortPicker : SettingsAction
    data class SelectChatAgentReasoningEffort(val effort: ReasoningEffort) : SettingsAction

    data class ToggleChatAutoPlayReplies(val enabled: Boolean) : SettingsAction

    data object OpenChatContextMessageLimitPicker : SettingsAction
    data object DismissChatContextMessageLimitPicker : SettingsAction
    data class SelectChatContextMessageLimit(val limit: Int?) : SettingsAction

    data class UpdateOpenRouterApiKeyDraft(val value: String) : SettingsAction
    data object ToggleOpenRouterApiKeyVisibility : SettingsAction
    data object SaveOpenRouterApiKey : SettingsAction
    data object RequestClearOpenRouterApiKey : SettingsAction
    data object DismissClearOpenRouterApiKeyDialog : SettingsAction
    data object ConfirmClearOpenRouterApiKey : SettingsAction

    data class UpdateChatAgentApiKeyDraft(val value: String) : SettingsAction
    data object ToggleChatAgentApiKeyVisibility : SettingsAction
    data object SaveChatAgentApiKey : SettingsAction
    data object RequestClearChatAgentApiKey : SettingsAction
    data object DismissClearChatAgentApiKeyDialog : SettingsAction
    data object ConfirmClearChatAgentApiKey : SettingsAction

    data class SelectPromptEditorTab(val tab: PromptEditorTab) : SettingsAction
    data class UpdateChatAdditionalSystemPromptDraft(val value: String) : SettingsAction
    data object SaveChatAdditionalSystemPrompt : SettingsAction
    data object ResetChatAdditionalSystemPrompt : SettingsAction
    data object ClearChatAdditionalSystemPrompt : SettingsAction
    data class SelectChatPromptHistoryEntry(val id: String) : SettingsAction
    data class DeleteChatPromptHistoryEntry(val id: String) : SettingsAction

    data class UpdateSummarizationSystemPromptDraft(val value: String) : SettingsAction
    data object SaveSummarizationSystemPrompt : SettingsAction
    data object ResetSummarizationSystemPrompt : SettingsAction
    data object ClearSummarizationSystemPrompt : SettingsAction

    data class UpdateModelSearchQuery(val role: ModelRole, val query: String) : SettingsAction
    data class OpenAddCustomModelDialog(val role: ModelRole) : SettingsAction
    data object DismissAddCustomModelDialog : SettingsAction
    data class UpdateCustomModelIdDraft(val value: String) : SettingsAction
    data class UpdateCustomModelNameDraft(val value: String) : SettingsAction
    data class UpdateCustomModelInputRateDraft(val value: String) : SettingsAction
    data class UpdateCustomModelOutputRateDraft(val value: String) : SettingsAction
    data class UpdateCustomModelPerMinuteRateDraft(val value: String) : SettingsAction
    data class UpdateCustomModelPer1KCharsRateDraft(val value: String) : SettingsAction
    data object SaveCustomModel : SettingsAction
    data class DeleteCustomModel(val providerId: String, val role: ModelRole, val modelId: String) : SettingsAction
}
