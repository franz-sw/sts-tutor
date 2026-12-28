package de.franzsw.ststutor.settings.domain

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.pricing.ModelPricing

data class ProviderOption(
    val id: String,
    val displayName: String,
)

data class ProviderModelOption(
    val id: String,
    val displayName: String,
    val pricing: ModelPricing? = null,
    val isCustom: Boolean = false,
    /** Reasoning efforts this model accepts for its role; empty means unsupported. */
    val supportedReasoningEfforts: Set<ReasoningEffort> = emptySet(),
    /** True when the model requires reasoning (`none` is never offered). */
    val reasoningMandatory: Boolean = false,
)

interface ProviderCatalog {
    fun availableProviders(): List<ProviderOption>

    fun modelsForProvider(providerId: String): List<ProviderModelOption>

    fun defaultModelNameForProvider(providerId: String): String?

    fun summarizationModelsForProvider(providerId: String): List<ProviderModelOption>

    fun defaultSummarizationModelNameForProvider(providerId: String): String?

    fun defaultProviderId(): String?

    fun availableChatSttProviders(): List<ProviderOption> = emptyList()

    fun chatSttModelsForProvider(providerId: String): List<ProviderModelOption> = emptyList()

    fun defaultChatSttModelNameForProvider(providerId: String): String? = null

    fun availableChatTtsProviders(): List<ProviderOption> = emptyList()

    fun chatTtsModelsForProvider(providerId: String): List<ProviderModelOption> = emptyList()

    fun defaultChatTtsModelNameForProvider(providerId: String): String? = null

    fun availableChatAgentProviders(): List<ProviderOption> = availableProviders()

    fun chatAgentModelsForProvider(providerId: String): List<ProviderModelOption> =
        summarizationModelsForProvider(providerId)

    fun defaultChatAgentModelNameForProvider(providerId: String): String? =
        defaultSummarizationModelNameForProvider(providerId)

    fun localModelsFor(providerId: String, role: ModelRole): List<ProviderModelOption> =
        when (role) {
            ModelRole.VOICE -> modelsForProvider(providerId)
            ModelRole.SUMMARIZATION -> summarizationModelsForProvider(providerId)
            ModelRole.CHAT_STT -> chatSttModelsForProvider(providerId)
            ModelRole.CHAT_TTS -> chatTtsModelsForProvider(providerId)
            ModelRole.CHAT_AGENT -> chatAgentModelsForProvider(providerId)
        }

    /**
     * Reasoning efforts for [modelId] on [providerId], resolving OpenRouter
     * cached catalog metadata first and the built-in table second (mirrors the
     * runtime precedence). Empty means unsupported.
     */
    suspend fun supportedReasoningEfforts(
        providerId: String,
        modelId: String,
    ): Set<ReasoningEffort> = emptySet()

    suspend fun searchModels(
        providerId: String,
        role: ModelRole,
        query: String,
    ): Result<List<ProviderModelOption>> {
        val normalized = query.trim().lowercase()
        val local = localModelsFor(providerId, role)
        val filtered = if (normalized.isEmpty()) {
            local
        } else {
            local.filter {
                it.id.lowercase().contains(normalized) ||
                    it.displayName.lowercase().contains(normalized)
            }
        }
        return Result.success(filtered)
    }
}
