package de.franzsw.ststutor.settings.presentation

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.usage.domain.CategoryModelUsage
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.CustomModel
import de.franzsw.ststutor.settings.domain.ModelRole
import de.franzsw.ststutor.settings.domain.PromptHistoryEntry
import de.franzsw.ststutor.settings.domain.ProviderModelOption
import de.franzsw.ststutor.settings.domain.ProviderOption

data class UsageCellProjection(
    val primaryUnits: String,
    val costUsd: String,
)

data class StatsModelRow(
    val label: String,
    val today: UsageCellProjection,
    val month: UsageCellProjection,
    val total: UsageCellProjection,
)

data class AccumulatedCosts(
    val today: String,
    val month: String,
    val total: String,
)

data class SettingsStatsProjection(
    val liveStsRows: List<StatsModelRow> = emptyList(),
    val liveSummarizationRows: List<StatsModelRow> = emptyList(),
    val chatSttRows: List<StatsModelRow> = emptyList(),
    val chatTtsRows: List<StatsModelRow> = emptyList(),
    val chatAgentRows: List<StatsModelRow> = emptyList(),
    val totalStsRow: StatsModelRow? = null,
    val totalTtsRow: StatsModelRow? = null,
    val totalSttRow: StatsModelRow? = null,
    val totalLlmRow: StatsModelRow? = null,
    val liveAccumulatedCosts: AccumulatedCosts? = null,
    val chatAccumulatedCosts: AccumulatedCosts? = null,
    val totalAccumulatedCosts: AccumulatedCosts? = null,
) {
    val hasLiveUsage: Boolean get() = liveStsRows.isNotEmpty() || liveSummarizationRows.isNotEmpty()
    val hasChatUsage: Boolean get() = chatSttRows.isNotEmpty() || chatTtsRows.isNotEmpty() || chatAgentRows.isNotEmpty()
    val hasTotalUsage: Boolean get() = totalStsRow != null || totalTtsRow != null || totalSttRow != null || totalLlmRow != null
}

enum class PromptEditorTab {
    LIVE,
    CHAT,
}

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
    val stsReasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
    val summarizationReasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
    val chatAgentReasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
    val stsSupportedReasoningEfforts: Set<ReasoningEffort> = emptySet(),
    val summarizationSupportedReasoningEfforts: Set<ReasoningEffort> = emptySet(),
    val chatAgentSupportedReasoningEfforts: Set<ReasoningEffort> = emptySet(),
    val showStsReasoningEffortPicker: Boolean = false,
    val showSummarizationReasoningEffortPicker: Boolean = false,
    val showChatAgentReasoningEffortPicker: Boolean = false,
    val showClearApiKeyDialog: Boolean = false,
    val chatSttProviderId: String = AppSettings.DEFAULT_CHAT_STT_PROVIDER_ID,
    val chatSttModelName: String = AppSettings.DEFAULT_CHAT_STT_MODEL_NAME,
    val chatTtsProviderId: String = AppSettings.DEFAULT_CHAT_TTS_PROVIDER_ID,
    val chatTtsModelName: String = AppSettings.DEFAULT_CHAT_TTS_MODEL_NAME,
    val chatTtsVoiceId: String = AppSettings.DEFAULT_CHAT_TTS_VOICE_ID,
    val chatTtsVoiceIdDraft: String = AppSettings.DEFAULT_CHAT_TTS_VOICE_ID,
    val chatAgentProviderId: String = AppSettings.DEFAULT_CHAT_AGENT_PROVIDER_ID,
    val chatAgentModelName: String = AppSettings.DEFAULT_CHAT_AGENT_MODEL_NAME,
    val chatAutoPlayReplies: Boolean = AppSettings.DEFAULT_CHAT_AUTO_PLAY_REPLIES,
    val chatContextMessageLimit: Int? = AppSettings.DEFAULT_CHAT_CONTEXT_MESSAGE_LIMIT,
    val showChatContextMessageLimitPicker: Boolean = false,
    val availableChatSttProviders: List<ProviderOption> = emptyList(),
    val availableChatSttModels: List<ProviderModelOption> = emptyList(),
    val availableChatTtsProviders: List<ProviderOption> = emptyList(),
    val availableChatTtsModels: List<ProviderModelOption> = emptyList(),
    val availableChatAgentProviders: List<ProviderOption> = emptyList(),
    val availableChatAgentModels: List<ProviderModelOption> = emptyList(),
    val hasOpenRouterApiKey: Boolean = false,
    val hasChatAgentApiKey: Boolean = false,
    val isReadyForChat: Boolean = false,
    val openRouterApiKeyDraft: String = "",
    val isOpenRouterApiKeyVisible: Boolean = false,
    val showClearOpenRouterApiKeyDialog: Boolean = false,
    val chatAgentApiKeyDraft: String = "",
    val isChatAgentApiKeyVisible: Boolean = false,
    val showClearChatAgentApiKeyDialog: Boolean = false,
    val showChatSttModelPicker: Boolean = false,
    val showChatTtsModelPicker: Boolean = false,
    val showChatAgentProviderPicker: Boolean = false,
    val showChatAgentModelPicker: Boolean = false,
    val validationError: String? = null,
    val isSaving: Boolean = false,
    val isLoading: Boolean = true,
    val usageByModel: List<CategoryModelUsage> = emptyList(),
    val statsProjection: SettingsStatsProjection = SettingsStatsProjection(),
    val selectedPromptTab: PromptEditorTab = PromptEditorTab.LIVE,
    val additionalSystemPrompt: String = AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT,
    val additionalSystemPromptDraft: String = AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT,
    val isSavingAdditionalSystemPrompt: Boolean = false,
    val promptHistory: List<PromptHistoryEntry> = emptyList(),
    val chatAdditionalSystemPrompt: String = AppSettings.DEFAULT_CHAT_ADDITIONAL_SYSTEM_PROMPT,
    val chatAdditionalSystemPromptDraft: String = AppSettings.DEFAULT_CHAT_ADDITIONAL_SYSTEM_PROMPT,
    val isSavingChatAdditionalSystemPrompt: Boolean = false,
    val chatPromptHistory: List<PromptHistoryEntry> = emptyList(),
    val summarizationSystemPrompt: String = AppSettings.DEFAULT_SUMMARIZATION_SYSTEM_PROMPT,
    val summarizationSystemPromptDraft: String = AppSettings.DEFAULT_SUMMARIZATION_SYSTEM_PROMPT,
    val isSavingSummarizationSystemPrompt: Boolean = false,
    val customModels: List<CustomModel> = emptyList(),
    val modelSearchQuery: String = "",
    val modelSearchResults: List<ProviderModelOption> = emptyList(),
    val isSearchingModels: Boolean = false,
    val customModelDialogRole: ModelRole? = null,
    val customModelIdDraft: String = "",
    val customModelNameDraft: String = "",
    val customModelInputRateDraft: String = "",
    val customModelOutputRateDraft: String = "",
    val customModelPerMinuteRateDraft: String = "",
    val customModelPer1KCharsRateDraft: String = "",
)
