package de.franzsw.ststutor.livetutor.domain

interface ProviderRegistry {
    fun getProvider(providerId: String): SpeechToSpeechProvider?

    fun requireProvider(providerId: String): SpeechToSpeechProvider

    fun availableProviders(): List<SpeechToSpeechProvider>
}

class DefaultProviderRegistry(
    providers: List<SpeechToSpeechProvider>,
) : ProviderRegistry {
    private val providersById: Map<String, SpeechToSpeechProvider> =
        providers.associateBy { it.id }

    override fun getProvider(providerId: String): SpeechToSpeechProvider? =
        providersById[providerId]

    override fun requireProvider(providerId: String): SpeechToSpeechProvider =
        providersById[providerId]
            ?: throw IllegalArgumentException(
                "No SpeechToSpeechProvider registered for id '$providerId'. " +
                    "Available: ${providersById.keys.sorted()}"
            )

    override fun availableProviders(): List<SpeechToSpeechProvider> =
        providersById.values.toList()
}
