package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.AudioFormat
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import de.franzsw.ststutor.livetutor.domain.VoiceSessionEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenRouterVoiceProviderTest {

    @Test
    fun supportedModelsAndDefaultsMatchSpec() {
        val provider = OpenRouterVoiceProvider(socketFactory = { _, _ -> error("unused") })
        assertEquals("openrouter", provider.id)
        assertEquals("OpenRouter", provider.displayName)
        assertEquals("openai/gpt-realtime-2.1", provider.defaultModelName)
        assertEquals(
            listOf("openai/gpt-realtime-2.1", "openai/gpt-realtime-2.1-mini", "x-ai/grok-voice"),
            provider.supportedModels.map { it.id },
        )
    }

    @Test
    fun sessionUpdateAdaptsTranscriptionConfigForGrokVsOpenAi() {
        val grokEvent = buildOpenRouterSessionUpdateEvent(
            VoiceSessionConfig(
                apiKey = "or-key",
                modelName = "x-ai/grok-voice",
                systemInstructions = "Be helpful",
                audioFormat = AudioFormat(),
            ),
        )
        val grokJson = openRouterJson.parseToJsonElement(openRouterJson.encodeToString(grokEvent)).jsonObject
        val grokTranscription = grokJson["session"]!!.jsonObject["audio"]!!.jsonObject["input"]!!.jsonObject["transcription"]!!.jsonObject
        assertTrue(grokTranscription.isEmpty())

        val openAiEvent = buildOpenRouterSessionUpdateEvent(
            VoiceSessionConfig(
                apiKey = "or-key",
                modelName = "openai/gpt-realtime-2.1",
                systemInstructions = "Be helpful",
                audioFormat = AudioFormat(),
            ),
        )
        val openAiJson = openRouterJson.parseToJsonElement(openRouterJson.encodeToString(openAiEvent)).jsonObject
        val openAiTranscription = openAiJson["session"]!!.jsonObject["audio"]!!.jsonObject["input"]!!.jsonObject["transcription"]!!.jsonObject
        assertEquals("gpt-transcribe", openAiTranscription["model"]?.jsonPrimitive?.content)
    }

    @Test
    fun sessionConnectsSendsSessionUpdateAndEmitsUsageReported() = runTest {
        val sentFrames = mutableListOf<String>()
        val incoming = MutableSharedFlow<String>(extraBufferCapacity = 8)
        val fakeSocket = object : OpenAiRealtimeSocket {
            override val incomingTextFrames: Flow<String> = incoming

            override suspend fun sendText(text: String) {
                sentFrames += text
            }

            override suspend fun close(reason: String) = Unit
        }
        var capturedModel = ""
        val provider = OpenRouterVoiceProvider(
            socketFactory = { model, _ ->
                capturedModel = model
                fakeSocket
            },
            dispatcher = UnconfinedTestDispatcher(testScheduler),
        )

        val session = provider.createSession(
            VoiceSessionConfig(
                apiKey = "or-key",
                modelName = "",
                systemInstructions = "Tutor prompt",
            ),
        )
        val collected = mutableListOf<VoiceSessionEvent>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            session.events.take(2).toList(collected)
        }
        session.connect()
        assertEquals("openai/gpt-realtime-2.1", capturedModel)
        assertTrue(sentFrames.single().contains("\"type\":\"session.update\""))

        incoming.emit("""{"type":"response.done","response":{"id":"r1","usage":{"input_tokens":100,"output_tokens":60,"cost":0.0025}}}""")
        collectJob.join()

        assertIs<VoiceSessionEvent.Connected>(collected[0])
        val usage = assertIs<VoiceSessionEvent.UsageReported>(collected[1])
        assertEquals(100L, usage.inputTokens)
        assertEquals(60L, usage.outputTokens)
        assertEquals(0.0025, usage.costUsd!!, 1e-9)
        session.disconnect()
    }

    @Test
    fun parseOpenRouterServerEventHandlesMissingUsageSafely() {
        val event = assertIs<OpenRouterServerEvent.ResponseDone>(
            parseOpenRouterServerEvent("""{"type":"response.done"}"""),
        )
        assertNull(event.usage)
    }
}
