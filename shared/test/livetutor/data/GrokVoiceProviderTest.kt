package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GrokVoiceProviderTest {

    private class FakeGrokSocket : GrokRealtimeSocket {
        private val incoming = Channel<Result<String>>(Channel.UNLIMITED)

        override val incomingTextFrames: Flow<String> = flow {
            for (item in incoming) {
                emit(item.getOrThrow())
            }
        }

        override suspend fun sendText(text: String) = Unit
        override suspend fun close(reason: String) {
            incoming.close()
        }
    }

    @Test
    fun supportedModelsContainsDefaultAndLatest() {
        val provider = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { _, _ -> FakeGrokSocket() },
            dispatcher = UnconfinedTestDispatcher(),
        )

        assertEquals("grok-voice-3.0", provider.defaultModelName)
        assertEquals(
            listOf("grok-voice-3.0", "grok-voice-latest"),
            provider.supportedModels.map { it.id },
        )
        assertTrue(provider.supportedModels.isNotEmpty())
        assertTrue(provider.supportedModels.any { it.id == provider.defaultModelName })
        assertEquals("Grok Voice 3.0", provider.supportedModels.first { it.id == "grok-voice-3.0" }.displayName)
    }

    @Test
    fun createSessionDefaultsBlankModelToDefaultModelName() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        var capturedModel = ""
        val provider = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { model, _ ->
                capturedModel = model
                FakeGrokSocket()
            },
            dispatcher = dispatcher,
        )

        val session = provider.createSession(
            VoiceSessionConfig(
                modelName = "   ",
                apiKey = "key",
                systemInstructions = "instructions",
            ),
        )
        session.connect()

        assertEquals("grok-voice-3.0", capturedModel)
        session.disconnect()
    }

    @Test
    fun createSessionPreservesExplicitModelName() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        var capturedModel = ""
        val provider = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { model, _ ->
                capturedModel = model
                FakeGrokSocket()
            },
            dispatcher = dispatcher,
        )

        val session = provider.createSession(
            VoiceSessionConfig(
                modelName = "grok-voice-latest",
                apiKey = "key",
                systemInstructions = "instructions",
            ),
        )
        session.connect()

        assertEquals("grok-voice-latest", capturedModel)
        session.disconnect()
    }
}
