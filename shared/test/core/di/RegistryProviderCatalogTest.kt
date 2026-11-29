package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.livetutor.domain.DefaultProviderRegistry
import de.franzsw.ststutor.livetutor.domain.ModelOption
import de.franzsw.ststutor.livetutor.domain.RealtimeVoiceSession
import de.franzsw.ststutor.livetutor.domain.SpeechToSpeechProvider
import de.franzsw.ststutor.livetutor.domain.ToolCallResult
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import de.franzsw.ststutor.livetutor.domain.VoiceSessionEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegistryProviderCatalogTest {

    private class StubProvider(
        override val id: String,
        override val displayName: String,
        override val supportedModels: List<ModelOption>,
        override val defaultModelName: String,
    ) : SpeechToSpeechProvider {
        override fun createSession(config: VoiceSessionConfig): RealtimeVoiceSession =
            object : RealtimeVoiceSession {
                override val events: Flow<VoiceSessionEvent> = emptyFlow()
                override suspend fun connect() = Unit
                override suspend fun disconnect() = Unit
                override suspend fun sendAudioChunk(pcmBytes: ByteArray) = Unit
                override suspend fun submitToolResult(result: ToolCallResult) = Unit
                override suspend fun interrupt() = Unit
            }
    }

    private fun grokStub() = StubProvider(
        id = "grok_voice",
        displayName = "xAI Grok Voice 3.0",
        supportedModels = listOf(
            ModelOption(id = "grok-voice-3.0", displayName = "Grok Voice 3.0"),
            ModelOption(id = "grok-voice-latest", displayName = "Grok Voice (Latest)"),
        ),
        defaultModelName = "grok-voice-3.0",
    )

    @Test
    fun mapsProviderAndModelOptionsPreservingIdsAndDisplayNames() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(listOf(grokStub())))

        assertEquals(
            listOf(de.franzsw.ststutor.settings.domain.ProviderOption(id = "grok_voice", displayName = "xAI Grok Voice 3.0")),
            catalog.availableProviders(),
        )
        assertEquals(
            listOf(
                de.franzsw.ststutor.settings.domain.ProviderModelOption(id = "grok-voice-3.0", displayName = "Grok Voice 3.0"),
                de.franzsw.ststutor.settings.domain.ProviderModelOption(id = "grok-voice-latest", displayName = "Grok Voice (Latest)"),
            ),
            catalog.modelsForProvider("grok_voice"),
        )
    }

    @Test
    fun defaultModelIsContainedInSupportedModels() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(listOf(grokStub())))

        val models = catalog.modelsForProvider("grok_voice")
        val defaultModel = catalog.defaultModelNameForProvider("grok_voice")

        assertEquals("grok-voice-3.0", defaultModel)
        assertTrue(models.any { it.id == defaultModel })
    }

    @Test
    fun defaultProviderIsFirstAvailableProvider() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(listOf(grokStub())))

        assertEquals("grok_voice", catalog.defaultProviderId())
    }

    @Test
    fun unknownProviderReturnsEmptyModelsAndNullDefault() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(listOf(grokStub())))

        assertTrue(catalog.modelsForProvider("unknown_provider").isEmpty())
        assertNull(catalog.defaultModelNameForProvider("unknown_provider"))
    }

    @Test
    fun emptyRegistryReturnsEmptyProvidersAndNullDefaultProvider() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(emptyList()))

        assertTrue(catalog.availableProviders().isEmpty())
        assertNull(catalog.defaultProviderId())
    }
}
