package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.ToolCallRequest
import de.franzsw.ststutor.livetutor.domain.ToolCallResult
import de.franzsw.ststutor.livetutor.domain.ToolDefinition
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import de.franzsw.ststutor.livetutor.domain.VoiceSessionEvent
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GrokRealtimeSessionTest {

    private class FakeGrokRealtimeSocket : GrokRealtimeSocket {
        private val incoming = Channel<Result<String>>(Channel.UNLIMITED)
        val sentFrames = mutableListOf<String>()
        var closed = false
            private set

        override val incomingTextFrames: Flow<String> = flow {
            for (item in incoming) {
                emit(item.getOrThrow())
            }
        }

        override suspend fun sendText(text: String) {
            check(!closed) { "Socket is closed" }
            sentFrames.add(text)
        }

        override suspend fun close(reason: String) {
            closed = true
            incoming.close()
        }

        fun emitServerFrame(json: String) {
            incoming.trySend(Result.success(json))
        }

        fun failWith(error: Throwable) {
            incoming.trySend(Result.failure(error))
        }
    }

    private fun testConfig(
        modelName: String = "grok-voice-3.0",
        apiKey: String = "xai-test-key",
    ): VoiceSessionConfig = VoiceSessionConfig(
        modelName = modelName,
        apiKey = apiKey,
        systemInstructions = "You are a helpful German tutor.",
        voiceId = "ara",
        language = "de",
        tools = listOf(
            ToolDefinition(
                name = "save_vocabulary",
                description = "Persist unknown word",
                parameters = buildJsonObject { put("type", "object") },
            ),
        ),
    )

    @Test
    fun providerDefaultsBlankModelToGrokVoice30() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val fakeSocket = FakeGrokRealtimeSocket()
        var capturedModel = ""
        var capturedApiKey = ""
        val provider = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { model, key ->
                capturedModel = model
                capturedApiKey = key
                fakeSocket
            },
            dispatcher = dispatcher,
        )

        assertEquals("grok_voice", provider.id)
        assertEquals("xAI", provider.displayName)

        val session = provider.createSession(testConfig(modelName = "   ", apiKey = "secret-key"))
        session.connect()

        assertEquals("grok-voice-3.0", capturedModel)
        assertEquals("secret-key", capturedApiKey)

        session.disconnect()
    }

    @Test
    fun connectSendsSessionUpdateAndEmitsConnected() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val fakeSocket = FakeGrokRealtimeSocket()
        val provider = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { _, _ -> fakeSocket },
            dispatcher = dispatcher,
        )
        val session = provider.createSession(testConfig())
        val collected = mutableListOf<VoiceSessionEvent>()
        val collectJob = launch(dispatcher) { session.events.collect { collected.add(it) } }

        session.connect()

        assertEquals(1, fakeSocket.sentFrames.size)
        val sentJson = grokJson.parseToJsonElement(fakeSocket.sentFrames.first()).jsonObject
        assertEquals("session.update", sentJson["type"]?.jsonPrimitive?.content)
        assertEquals(
            "You are a helpful German tutor.",
            sentJson["session"]?.jsonObject?.get("instructions")?.jsonPrimitive?.content,
        )
        val sessionJson = sentJson["session"]!!.jsonObject
        val languageHint = sessionJson["audio"]!!.jsonObject["input"]!!.jsonObject["transcription"]!!
            .jsonObject["language_hint"]!!.jsonPrimitive.content
        assertEquals("de", languageHint)
        assertEquals<List<VoiceSessionEvent>>(listOf(VoiceSessionEvent.Connected), collected)

        session.disconnect()
        collectJob.cancel()
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun bidirectionalAudioStreamingEncodesAndDecodesPcm16Chunks() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val fakeSocket = FakeGrokRealtimeSocket()
        val session = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { _, _ -> fakeSocket },
            dispatcher = dispatcher,
        ).createSession(testConfig())
        val collected = mutableListOf<VoiceSessionEvent>()
        val collectJob = launch(dispatcher) { session.events.collect { collected.add(it) } }

        session.connect()

        val micBytes = byteArrayOf(10, 20, 30, 40)
        session.sendAudioChunk(micBytes)

        val appendJson = grokJson.parseToJsonElement(fakeSocket.sentFrames[1]).jsonObject
        assertEquals("input_audio_buffer.append", appendJson["type"]?.jsonPrimitive?.content)
        assertEquals(Base64.encode(micBytes), appendJson["audio"]?.jsonPrimitive?.content)

        val outBytes1 = byteArrayOf(1, 2, 3, 4)
        val outBytes2 = byteArrayOf(5, 6, 7, 8)
        fakeSocket.emitServerFrame("""{"type":"response.output_audio.delta","delta":"${Base64.encode(outBytes1)}"}""")
        fakeSocket.emitServerFrame("""{"type":"response.audio.delta","delta":"${Base64.encode(outBytes2)}"}""")
        fakeSocket.emitServerFrame("""{"type":"response.output_audio.done"}""")

        assertEquals(
            listOf(
                VoiceSessionEvent.Connected,
                VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = true),
                VoiceSessionEvent.AudioOutputChunk(outBytes1),
                VoiceSessionEvent.AudioOutputChunk(outBytes2),
                VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false),
            ),
            collected,
        )

        session.disconnect()
        collectJob.cancel()
    }

    @OptIn(ExperimentalEncodingApi::class)
    @Test
    fun bargeInOnSpeechStartedAndExplicitInterruptCancelAssistantResponse() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val fakeSocket = FakeGrokRealtimeSocket()
        val session = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { _, _ -> fakeSocket },
            dispatcher = dispatcher,
        ).createSession(testConfig())
        val collected = mutableListOf<VoiceSessionEvent>()
        val collectJob = launch(dispatcher) { session.events.collect { collected.add(it) } }

        session.connect()

        // Start assistant speaking
        fakeSocket.emitServerFrame("""{"type":"response.output_audio.delta","delta":"${Base64.encode(byteArrayOf(1, 2))}"}""")
        // User barges in
        fakeSocket.emitServerFrame("""{"type":"input_audio_buffer.speech_started"}""")
        fakeSocket.emitServerFrame("""{"type":"input_audio_buffer.speech_stopped"}""")

        assertEquals(VoiceSessionEvent.UserSpeechStarted, collected[3])
        assertEquals(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false), collected[4])
        assertEquals(VoiceSessionEvent.UserSpeechStopped, collected[5])
        val cancelJson1 = grokJson.parseToJsonElement(fakeSocket.sentFrames[1]).jsonObject
        assertEquals("response.cancel", cancelJson1["type"]?.jsonPrimitive?.content)

        // Start speaking again, then explicit interrupt()
        fakeSocket.emitServerFrame("""{"type":"response.output_audio.delta","delta":"${Base64.encode(byteArrayOf(3, 4))}"}""")
        session.interrupt()

        val cancelJson2 = grokJson.parseToJsonElement(fakeSocket.sentFrames[2]).jsonObject
        assertEquals("response.cancel", cancelJson2["type"]?.jsonPrimitive?.content)
        assertEquals(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false), collected.last())

        session.disconnect()
        collectJob.cancel()
    }

    @Test
    fun toolCallRoundTripEmitsRequestAndSendsFunctionCallOutputThenResponseCreate() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val fakeSocket = FakeGrokRealtimeSocket()
        val session = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { _, _ -> fakeSocket },
            dispatcher = dispatcher,
        ).createSession(testConfig())
        val collected = mutableListOf<VoiceSessionEvent>()
        val collectJob = launch(dispatcher) { session.events.collect { collected.add(it) } }

        session.connect()

        fakeSocket.emitServerFrame(
            """{"type":"response.function_call_arguments.done","call_id":"call_99","name":"save_vocabulary","arguments":"{\"word\":\"Haus\"}"}""",
        )

        val requestEvent = assertIs<VoiceSessionEvent.ToolCallRequested>(collected.last())
        assertEquals(
            ToolCallRequest(
                callId = "call_99",
                name = "save_vocabulary",
                argumentsJson = """{"word":"Haus"}""",
            ),
            requestEvent.request,
        )

        session.submitToolResult(
            ToolCallResult(
                callId = "call_99",
                outputJson = """{"saved":true}""",
            ),
        )

        val itemCreateJson = grokJson.parseToJsonElement(fakeSocket.sentFrames[1]).jsonObject
        assertEquals("conversation.item.create", itemCreateJson["type"]?.jsonPrimitive?.content)
        val item = itemCreateJson["item"]!!.jsonObject
        assertEquals("function_call_output", item["type"]?.jsonPrimitive?.content)
        assertEquals("call_99", item["call_id"]?.jsonPrimitive?.content)
        assertEquals("""{"saved":true}""", item["output"]?.jsonPrimitive?.content)

        val responseCreateJson = grokJson.parseToJsonElement(fakeSocket.sentFrames[2]).jsonObject
        assertEquals("response.create", responseCreateJson["type"]?.jsonPrimitive?.content)

        session.disconnect()
        collectJob.cancel()
    }

    @Test
    fun auth401And403FailuresEmitNonRecoverableErrorAndDisconnected() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val mockEngine = MockEngine { request ->
            assertEquals("api.x.ai", request.url.host)
            assertEquals("grok-voice-3.0", request.url.parameters["model"])
            assertEquals("Bearer bad-key", request.headers[HttpHeaders.Authorization])
            respond(
                content = """{"error":"Unauthorized"}""",
                status = HttpStatusCode.Unauthorized,
            )
        }
        val httpClient = HttpClient(mockEngine) {
            install(WebSockets)
        }
        val session = GrokVoiceProvider(
            socketFactory = KtorGrokSocketFactory(httpClient),
            dispatcher = dispatcher,
        ).createSession(testConfig(apiKey = "bad-key"))

        val collected = mutableListOf<VoiceSessionEvent>()
        val collectJob = launch(dispatcher) { session.events.collect { collected.add(it) } }

        session.connect()

        val errorEvent = assertIs<VoiceSessionEvent.Error>(collected[0])
        assertFalse(errorEvent.isRecoverable)
        assertIs<VoiceSessionEvent.Disconnected>(collected[1])

        collectJob.cancel()
        httpClient.close()
    }

    @Test
    fun networkDropEmitsRecoverableErrorAndDisconnected() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val fakeSocket = FakeGrokRealtimeSocket()
        val session = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { _, _ -> fakeSocket },
            dispatcher = dispatcher,
        ).createSession(testConfig())
        val collected = mutableListOf<VoiceSessionEvent>()
        val collectJob = launch(dispatcher) { session.events.collect { collected.add(it) } }

        session.connect()
        fakeSocket.failWith(RuntimeException("Connection reset by peer"))

        assertEquals(VoiceSessionEvent.Connected, collected[0])
        val errorEvent = assertIs<VoiceSessionEvent.Error>(collected[1])
        assertTrue(errorEvent.isRecoverable)
        assertEquals("Connection reset by peer", errorEvent.message)
        assertIs<VoiceSessionEvent.Disconnected>(collected[2])
        assertTrue(fakeSocket.closed)

        collectJob.cancel()
    }

    @Test
    fun gracefulDisconnectClosesSocketOnceAndIsIdempotent() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val fakeSocket = FakeGrokRealtimeSocket()
        val session = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { _, _ -> fakeSocket },
            dispatcher = dispatcher,
        ).createSession(testConfig())
        val collected = mutableListOf<VoiceSessionEvent>()
        val collectJob = launch(dispatcher) { session.events.collect { collected.add(it) } }

        session.connect()
        session.disconnect()
        session.disconnect()

        assertTrue(fakeSocket.closed)
        assertEquals(
            listOf(
                VoiceSessionEvent.Connected,
                VoiceSessionEvent.Disconnected("Disconnected by client"),
            ),
            collected,
        )

        collectJob.cancel()
    }

    @Test
    fun transcriptEventsEmitUserAndAssistantTranscriptsIgnoringBlank() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val fakeSocket = FakeGrokRealtimeSocket()
        val session = GrokVoiceProvider(
            socketFactory = GrokSocketFactory { _, _ -> fakeSocket },
            dispatcher = dispatcher,
        ).createSession(testConfig())
        val collected = mutableListOf<VoiceSessionEvent>()
        val collectJob = launch(dispatcher) { session.events.collect { collected.add(it) } }

        session.connect()
        fakeSocket.emitServerFrame("""{"type":"conversation.item.input_audio_transcription.completed","transcript":"  Hola  "}""")
        fakeSocket.emitServerFrame("""{"type":"conversation.item.input_audio_transcription.completed","transcript":"   "}""")
        fakeSocket.emitServerFrame("""{"type":"response.output_audio_transcript.done","transcript":"¡Hola! ¿Cómo estás?"}""")

        assertEquals(
            listOf(
                VoiceSessionEvent.Connected,
                VoiceSessionEvent.TranscriptReceived(
                    role = de.franzsw.ststutor.livetutor.domain.TranscriptRole.USER,
                    text = "Hola",
                ),
                VoiceSessionEvent.TranscriptReceived(
                    role = de.franzsw.ststutor.livetutor.domain.TranscriptRole.ASSISTANT,
                    text = "¡Hola! ¿Cómo estás?",
                ),
            ),
            collected,
        )

        collectJob.cancel()
        session.disconnect()
    }
}
