package de.franzsw.ststutor.livetutor.fakes

import de.franzsw.ststutor.livetutor.domain.ModelOption
import de.franzsw.ststutor.livetutor.domain.RealtimeVoiceSession
import de.franzsw.ststutor.livetutor.domain.SpeechToSpeechProvider
import de.franzsw.ststutor.livetutor.domain.ToolCallRequest
import de.franzsw.ststutor.livetutor.domain.ToolCallResult
import de.franzsw.ststutor.livetutor.domain.TranscriptRole
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import de.franzsw.ststutor.livetutor.domain.VoiceSessionEvent
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

val DEFAULT_FAKE_MODEL_OPTIONS: List<ModelOption> = listOf(
    ModelOption(id = "fake-model-1", displayName = "Fake Model 1"),
    ModelOption(id = "fake-model-2", displayName = "Fake Model 2"),
)

val DEFAULT_FAKE_SUMMARIZATION_MODEL_OPTIONS: List<ModelOption> = listOf(
    ModelOption(id = "fake-summary-1", displayName = "Fake Summary 1"),
    ModelOption(id = "fake-summary-2", displayName = "Fake Summary 2"),
)

class FakeSpeechToSpeechProvider(
    override val id: String = "fake_provider",
    override val displayName: String = "Fake Speech-to-Speech Provider",
    override val supportedModels: List<ModelOption> = DEFAULT_FAKE_MODEL_OPTIONS,
    override val defaultModelName: String = DEFAULT_FAKE_MODEL_OPTIONS.first().id,
    override val supportedSummarizationModels: List<ModelOption> = DEFAULT_FAKE_SUMMARIZATION_MODEL_OPTIONS,
    override val defaultSummarizationModelName: String = DEFAULT_FAKE_SUMMARIZATION_MODEL_OPTIONS.first().id,
) : SpeechToSpeechProvider {
    private val _createdConfigs = mutableListOf<VoiceSessionConfig>()
    val createdConfigs: List<VoiceSessionConfig> get() = _createdConfigs.toList()

    private val _createdSessions = mutableListOf<FakeRealtimeVoiceSession>()
    val createdSessions: List<FakeRealtimeVoiceSession> get() = _createdSessions.toList()

    override fun createSession(config: VoiceSessionConfig): RealtimeVoiceSession {
        _createdConfigs.add(config)
        return FakeRealtimeVoiceSession(config).also { _createdSessions.add(it) }
    }
}

class FakeRealtimeVoiceSession(
    val config: VoiceSessionConfig,
) : RealtimeVoiceSession {
    private val _events = MutableSharedFlow<VoiceSessionEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: Flow<VoiceSessionEvent> = _events.asSharedFlow()

    var isConnected: Boolean = false
        private set

    var isAssistantSpeaking: Boolean = false
        private set

    var connectCount: Int = 0
        private set

    var disconnectCount: Int = 0
        private set

    var interruptCount: Int = 0
        private set

    private val _sentAudioChunks = mutableListOf<ByteArray>()
    val sentAudioChunks: List<ByteArray> get() = _sentAudioChunks.toList()

    private val _submittedToolResults = mutableListOf<ToolCallResult>()
    val submittedToolResults: List<ToolCallResult> get() = _submittedToolResults.toList()

    override suspend fun connect() {
        isConnected = true
        connectCount++
        _events.emit(VoiceSessionEvent.Connected)
    }

    override suspend fun disconnect() {
        if (isAssistantSpeaking) {
            isAssistantSpeaking = false
            _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
        }
        isConnected = false
        disconnectCount++
        _events.emit(VoiceSessionEvent.Disconnected())
    }

    override suspend fun sendAudioChunk(pcmBytes: ByteArray) {
        _sentAudioChunks.add(pcmBytes.copyOf())
    }

    override suspend fun submitToolResult(result: ToolCallResult) {
        _submittedToolResults.add(result)
    }

    override suspend fun interrupt() {
        interruptCount++
        if (isAssistantSpeaking) {
            isAssistantSpeaking = false
            _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
        }
    }

    suspend fun emitEvent(event: VoiceSessionEvent) {
        if (event is VoiceSessionEvent.AssistantSpeakingStateChanged) {
            isAssistantSpeaking = event.isSpeaking
        }
        _events.emit(event)
    }

    suspend fun simulateUserSpeechStarted() {
        _events.emit(VoiceSessionEvent.UserSpeechStarted)
    }

    suspend fun simulateUserSpeechStopped() {
        _events.emit(VoiceSessionEvent.UserSpeechStopped)
    }

    suspend fun simulateAssistantAudio(pcmBytes: ByteArray) {
        if (!isAssistantSpeaking) {
            isAssistantSpeaking = true
            _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = true))
        }
        _events.emit(VoiceSessionEvent.AudioOutputChunk(pcmBytes.copyOf()))
    }

    suspend fun simulateAssistantFinished() {
        if (isAssistantSpeaking) {
            isAssistantSpeaking = false
            _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
        }
    }

    suspend fun simulateToolCall(request: ToolCallRequest) {
        _events.emit(VoiceSessionEvent.ToolCallRequested(request))
    }

    suspend fun simulateTranscript(role: TranscriptRole, text: String) {
        _events.emit(VoiceSessionEvent.TranscriptReceived(role = role, text = text))
    }

    suspend fun simulateError(
        message: String,
        isRecoverable: Boolean = true,
        cause: Throwable? = null,
    ) {
        _events.emit(
            VoiceSessionEvent.Error(
                message = message,
                isRecoverable = isRecoverable,
                cause = cause,
            )
        )
    }
}
