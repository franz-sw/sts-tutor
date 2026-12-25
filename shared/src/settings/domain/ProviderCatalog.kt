package de.franzsw.ststutor.settings.domain

data class ProviderOption(
    val id: String,
    val displayName: String,
)

data class ProviderModelOption(
    val id: String,
    val displayName: String,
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
}
