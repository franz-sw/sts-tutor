package de.franzsw.ststutor.livetutor.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ProviderRegistryTest {

    private class StubProvider(
        override val id: String,
        override val displayName: String,
        override val supportedModels: List<ModelOption> = listOf(
            ModelOption(id = "stub-model", displayName = "Stub Model"),
        ),
        override val defaultModelName: String = "stub-model",
        override val supportedSummarizationModels: List<ModelOption> = listOf(
            ModelOption(id = "stub-summary-model", displayName = "Stub Summary Model"),
        ),
        override val defaultSummarizationModelName: String = "stub-summary-model",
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

    @Test
    fun getProviderReturnsMatchingProviderById() {
        val grok = StubProvider(id = "grok_voice", displayName = "xAI")
        val openai = StubProvider(id = "openai_realtime", displayName = "OpenAI")
        val registry = DefaultProviderRegistry(listOf(grok, openai))

        assertSame(grok, registry.getProvider("grok_voice"))
        assertSame(openai, registry.getProvider("openai_realtime"))
    }

    @Test
    fun getProviderReturnsNullForUnknownId() {
        val grok = StubProvider(id = "grok_voice", displayName = "xAI")
        val registry = DefaultProviderRegistry(listOf(grok))

        assertNull(registry.getProvider("unknown_provider"))
    }

    @Test
    fun requireProviderReturnsMatchingProviderOrThrowsForMissingId() {
        val grok = StubProvider(id = "grok_voice", displayName = "xAI")
        val registry = DefaultProviderRegistry(listOf(grok))

        assertSame(grok, registry.requireProvider("grok_voice"))

        val error = assertFailsWith<IllegalArgumentException> {
            registry.requireProvider("missing_provider")
        }
        assertTrue(error.message.orEmpty().contains("missing_provider"))
        assertTrue(error.message.orEmpty().contains("grok_voice"))
    }

    @Test
    fun availableProvidersListsAllRegisteredProviders() {
        val grok = StubProvider(id = "grok_voice", displayName = "xAI")
        val gemini = StubProvider(id = "gemini_live", displayName = "Gemini")
        val registry = DefaultProviderRegistry(listOf(grok, gemini))

        assertEquals(listOf(grok, gemini), registry.availableProviders())
        assertTrue(DefaultProviderRegistry(emptyList()).availableProviders().isEmpty())
    }
}
