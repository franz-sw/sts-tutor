package de.franzsw.ststutor.livetutor.domain

import de.franzsw.ststutor.livetutor.fakes.FakeRealtimeVoiceSession
import de.franzsw.ststutor.livetutor.fakes.FakeSpeechToSpeechProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FakeRealtimeVoiceSessionTest {

    private fun testConfig(): VoiceSessionConfig = VoiceSessionConfig(
        modelName = "grok-voice-3.0",
        apiKey = "test-api-key",
        systemInstructions = "You are a helpful Spanish tutor.",
        voiceId = "ara",
        audioFormat = AudioFormat(sampleRateHz = 24_000, channels = 1),
        tools = listOf(
            ToolDefinition(
                name = "log_vocabulary",
                description = "Persist an unknown word",
                parameters = buildJsonObject {
                    put("type", "object")
                },
            )
        ),
    )

    @Test
    fun connectAndDisconnectEmitLifecycleEventsAndTrackCounts() = runTest {
        val provider = FakeSpeechToSpeechProvider()
        val config = testConfig()
        val session = provider.createSession(config) as FakeRealtimeVoiceSession

        assertEquals(listOf(config), provider.createdConfigs)

        val collected = mutableListOf<VoiceSessionEvent>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            session.events.collect { collected.add(it) }
        }

        session.connect()
        assertTrue(session.isConnected)
        assertEquals(1, session.connectCount)

        session.disconnect()
        assertFalse(session.isConnected)
        assertEquals(1, session.disconnectCount)

        assertEquals(
            listOf(
                VoiceSessionEvent.Connected,
                VoiceSessionEvent.Disconnected(),
            ),
            collected,
        )
        job.cancel()
    }

    @Test
    fun audioStreamingRecordsSentChunksAndEmitsAssistantOutputChunks() = runTest {
        val provider = FakeSpeechToSpeechProvider()
        val session = provider.createSession(testConfig()) as FakeRealtimeVoiceSession

        val collected = mutableListOf<VoiceSessionEvent>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            session.events.collect { collected.add(it) }
        }

        session.connect()
        val micChunk = byteArrayOf(1, 2, 3, 4)
        session.sendAudioChunk(micChunk)
        assertEquals(1, session.sentAudioChunks.size)
        assertContentEquals(micChunk, session.sentAudioChunks.first())

        val assistantChunk = byteArrayOf(10, 20, 30)
        session.simulateAssistantAudio(assistantChunk)
        assertTrue(session.isAssistantSpeaking)

        assertEquals(
            listOf(
                VoiceSessionEvent.Connected,
                VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = true),
                VoiceSessionEvent.AudioOutputChunk(assistantChunk),
            ),
            collected,
        )
        job.cancel()
    }

    @Test
    fun bargeInInterruptStopsAssistantSpeakingAndEmitsStateChange() = runTest {
        val provider = FakeSpeechToSpeechProvider()
        val session = provider.createSession(testConfig()) as FakeRealtimeVoiceSession

        val collected = mutableListOf<VoiceSessionEvent>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            session.events.collect { collected.add(it) }
        }

        session.connect()
        session.simulateAssistantAudio(byteArrayOf(5, 6, 7))
        session.simulateUserSpeechStarted()
        session.interrupt()
        session.simulateUserSpeechStopped()

        assertFalse(session.isAssistantSpeaking)
        assertEquals(1, session.interruptCount)
        assertEquals(
            listOf(
                VoiceSessionEvent.Connected,
                VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = true),
                VoiceSessionEvent.AudioOutputChunk(byteArrayOf(5, 6, 7)),
                VoiceSessionEvent.UserSpeechStarted,
                VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false),
                VoiceSessionEvent.UserSpeechStopped,
            ),
            collected,
        )
        job.cancel()
    }

    @Test
    fun toolCallRequestAndSubmitToolResultRoundTrip() = runTest {
        val provider = FakeSpeechToSpeechProvider()
        val session = provider.createSession(testConfig()) as FakeRealtimeVoiceSession

        val collected = mutableListOf<VoiceSessionEvent>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            session.events.collect { collected.add(it) }
        }

        val request = ToolCallRequest(
            callId = "call_123",
            name = "log_vocabulary",
            argumentsJson = """{"word":"madrugada"}""",
        )
        session.simulateToolCall(request)

        val result = ToolCallResult(
            callId = "call_123",
            outputJson = """{"saved":true}""",
            isError = false,
        )
        session.submitToolResult(result)

        assertEquals<List<VoiceSessionEvent>>(
            listOf(VoiceSessionEvent.ToolCallRequested(request)),
            collected,
        )
        assertEquals(listOf(result), session.submittedToolResults)
        job.cancel()
    }

    @Test
    fun errorSimulationEmitsErrorEventWithClassification() = runTest {
        val provider = FakeSpeechToSpeechProvider()
        val session = provider.createSession(testConfig()) as FakeRealtimeVoiceSession

        val collected = mutableListOf<VoiceSessionEvent>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            session.events.collect { collected.add(it) }
        }

        session.simulateError(
            message = "WebSocket handshake failed",
            isRecoverable = false,
        )

        val event = assertIs<VoiceSessionEvent.Error>(collected.single())
        assertEquals("WebSocket handshake failed", event.message)
        assertFalse(event.isRecoverable)
        job.cancel()
    }
}
