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
class OpenAiVoiceProviderTest {

    private class FakeOpenAiSocket : OpenAiRealtimeSocket {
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
    fun supportedModelsContainsGptRealtime21AndMini() {
        val provider = OpenAiVoiceProvider(
            socketFactory = OpenAiSocketFactory { _, _ -> FakeOpenAiSocket() },
            dispatcher = UnconfinedTestDispatcher(),
        )

        assertEquals("openai_realtime", provider.id)
        assertEquals("OpenAI Realtime", provider.displayName)
        assertEquals("gpt-realtime-2.1", provider.defaultModelName)
        assertEquals(
            listOf("gpt-realtime-2.1", "gpt-realtime-2.1-mini"),
            provider.supportedModels.map { it.id },
        )
        assertTrue(provider.supportedModels.any { it.id == provider.defaultModelName })
        assertEquals(
            "GPT Realtime 2.1",
            provider.supportedModels.first { it.id == "gpt-realtime-2.1" }.displayName,
        )
        assertEquals(
            "GPT Realtime 2.1 Mini",
            provider.supportedModels.first { it.id == "gpt-realtime-2.1-mini" }.displayName,
        )
    }

    @Test
    fun createSessionDefaultsBlankModelToDefaultModelName() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        var capturedModel = ""
        val provider = OpenAiVoiceProvider(
            socketFactory = OpenAiSocketFactory { model, _ ->
                capturedModel = model
                FakeOpenAiSocket()
            },
            dispatcher = dispatcher,
        )

        val session = provider.createSession(
            VoiceSessionConfig(
                modelName = "   ",
                apiKey = "sk-key",
                systemInstructions = "instructions",
            ),
        )
        session.connect()

        assertEquals("gpt-realtime-2.1", capturedModel)
        session.disconnect()
    }

    @Test
    fun createSessionPreservesExplicitModelName() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        var capturedModel = ""
        val provider = OpenAiVoiceProvider(
            socketFactory = OpenAiSocketFactory { model, _ ->
                capturedModel = model
                FakeOpenAiSocket()
            },
            dispatcher = dispatcher,
        )

        val session = provider.createSession(
            VoiceSessionConfig(
                modelName = "gpt-realtime-2.1-mini",
                apiKey = "sk-key",
                systemInstructions = "instructions",
            ),
        )
        session.connect()

        assertEquals("gpt-realtime-2.1-mini", capturedModel)
        session.disconnect()
    }
}
