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
}
