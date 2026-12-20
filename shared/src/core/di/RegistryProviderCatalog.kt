package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.livetutor.domain.ProviderRegistry
import de.franzsw.ststutor.settings.domain.ProviderCatalog
import de.franzsw.ststutor.settings.domain.ProviderModelOption
import de.franzsw.ststutor.settings.domain.ProviderOption

class RegistryProviderCatalog(
    private val providerRegistry: ProviderRegistry,
) : ProviderCatalog {

    override fun availableProviders(): List<ProviderOption> =
        providerRegistry.availableProviders().map {
            ProviderOption(id = it.id, displayName = it.displayName)
        }

    override fun modelsForProvider(providerId: String): List<ProviderModelOption> =
        providerRegistry.getProvider(providerId)
            ?.supportedModels
            ?.map {
                ProviderModelOption(id = it.id, displayName = it.displayName)
            }
            ?: emptyList()

    override fun defaultModelNameForProvider(providerId: String): String? =
        providerRegistry.getProvider(providerId)?.defaultModelName

    override fun summarizationModelsForProvider(providerId: String): List<ProviderModelOption> =
        providerRegistry.getProvider(providerId)
            ?.supportedSummarizationModels
            ?.map {
                ProviderModelOption(id = it.id, displayName = it.displayName)
            }
            ?: emptyList()

    override fun defaultSummarizationModelNameForProvider(providerId: String): String? =
        providerRegistry.getProvider(providerId)?.defaultSummarizationModelName

    override fun defaultProviderId(): String? =
        providerRegistry.availableProviders().firstOrNull()?.id
}
