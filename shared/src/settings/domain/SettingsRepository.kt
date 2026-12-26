package de.franzsw.ststutor.settings.domain

import de.franzsw.ststutor.core.domain.ReasoningEffort
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settingsState: Flow<SettingsState>
    val promptHistory: Flow<List<PromptHistoryEntry>>
    val chatPromptHistory: Flow<List<PromptHistoryEntry>>
    val customModels: Flow<List<CustomModel>>

    suspend fun updateTargetLanguage(language: String)
    suspend fun updateUserLanguage(language: String)
    suspend fun updateCefrLevel(level: CefrLevel)
    suspend fun updateProviderId(providerId: String)
    suspend fun updateModelName(modelName: String)
    suspend fun updateStsReasoningEffort(effort: ReasoningEffort)
    suspend fun updateAdditionalSystemPrompt(prompt: String)
    suspend fun resetAdditionalSystemPrompt()
    suspend fun recordPromptHistory(text: String)
    suspend fun deletePromptHistoryEntry(id: String)
    suspend fun updateIncludeVocabularyInSession(enabled: Boolean)
    suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean)
    suspend fun updateSummarizationModelName(modelName: String)
    suspend fun updateSummarizationReasoningEffort(effort: ReasoningEffort)
    suspend fun updateSummarizationSystemPrompt(prompt: String)
    suspend fun resetSummarizationSystemPrompt()
    suspend fun saveApiKey(providerId: String, apiKey: String)
    suspend fun clearApiKey(providerId: String)

    suspend fun updateChatSttProviderId(providerId: String)
    suspend fun updateChatSttModelName(modelName: String)
    suspend fun updateChatTtsProviderId(providerId: String)
    suspend fun updateChatTtsModelName(modelName: String)
    suspend fun updateChatTtsVoiceId(voiceId: String)
    suspend fun updateChatAgentProviderId(providerId: String)
    suspend fun updateChatAgentModelName(modelName: String)
    suspend fun updateChatAgentReasoningEffort(effort: ReasoningEffort)
    suspend fun updateChatAutoPlayReplies(enabled: Boolean)
    suspend fun updateChatContextMessageLimit(limit: Int?)
    suspend fun updateChatIncludeVocabulary(enabled: Boolean)
    suspend fun updateChatSaveSessionPermanently(enabled: Boolean)
    suspend fun updateChatAdditionalSystemPrompt(prompt: String)
    suspend fun resetChatAdditionalSystemPrompt()
    suspend fun recordChatPromptHistory(text: String)
    suspend fun deleteChatPromptHistoryEntry(id: String)
    suspend fun saveCustomModel(model: CustomModel)
    suspend fun deleteCustomModel(providerId: String, role: ModelRole, modelId: String)
}
