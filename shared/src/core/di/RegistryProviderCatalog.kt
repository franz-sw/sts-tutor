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

    override fun availableChatSttProviders(): List<ProviderOption> = listOf(OPENROUTER_PROVIDER)

    override fun chatSttModelsForProvider(providerId: String): List<ProviderModelOption> =
        when (providerId) {
            OPENROUTER_PROVIDER_ID -> OPENROUTER_STT_MODELS
            else -> emptyList()
        }

    override fun defaultChatSttModelNameForProvider(providerId: String): String? =
        chatSttModelsForProvider(providerId).firstOrNull()?.id

    override fun availableChatTtsProviders(): List<ProviderOption> = listOf(OPENROUTER_PROVIDER)

    override fun chatTtsModelsForProvider(providerId: String): List<ProviderModelOption> =
        when (providerId) {
            OPENROUTER_PROVIDER_ID -> OPENROUTER_TTS_MODELS
            else -> emptyList()
        }

    override fun defaultChatTtsModelNameForProvider(providerId: String): String? =
        chatTtsModelsForProvider(providerId).firstOrNull()?.id

    override fun availableChatAgentProviders(): List<ProviderOption> = availableProviders()

    override fun chatAgentModelsForProvider(providerId: String): List<ProviderModelOption> =
        summarizationModelsForProvider(providerId)

    override fun defaultChatAgentModelNameForProvider(providerId: String): String? =
        defaultSummarizationModelNameForProvider(providerId)

    private companion object {
        const val OPENROUTER_PROVIDER_ID = "openrouter"
        val OPENROUTER_PROVIDER = ProviderOption(
            id = OPENROUTER_PROVIDER_ID,
            displayName = "OpenRouter",
        )
        val OPENROUTER_STT_MODELS = listOf(
            ProviderModelOption(id = "elevenlabs/scribe-v3", displayName = "ElevenLabs Scribe v3"),
            ProviderModelOption(id = "deepgram/nova-3", displayName = "Deepgram Nova-3"),
        )
        val OPENROUTER_TTS_MODELS = listOf(
            ProviderModelOption(id = "elevenlabs/eleven-flash-v2.5", displayName = "ElevenLabs Flash v2.5"),
            ProviderModelOption(id = "elevenlabs/eleven-v4-turbo", displayName = "ElevenLabs v4 Turbo"),
        )
    }
}
