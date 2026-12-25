package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.RealtimeVoiceSession
import de.franzsw.ststutor.livetutor.domain.ToolCallRequest
import de.franzsw.ststutor.livetutor.domain.ToolCallResult
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import de.franzsw.ststutor.livetutor.domain.VoiceSessionEvent
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal class GrokRealtimeSession(
    private val config: VoiceSessionConfig,
    private val socketFactory: GrokSocketFactory,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : RealtimeVoiceSession {

    private val _events = MutableSharedFlow<VoiceSessionEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: Flow<VoiceSessionEvent> = _events.asSharedFlow()

    private val lifecycleMutex = Mutex()
    private val sendMutex = Mutex()

    private var socket: GrokRealtimeSocket? = null
    private var sessionScope: CoroutineScope? = null
    private var readerJob: Job? = null
    private var isConnected: Boolean = false
    private var isAssistantSpeaking: Boolean = false

    override suspend fun connect() {
        val openedSocket: GrokRealtimeSocket = lifecycleMutex.withLock {
            if (isConnected) return
            try {
                socketFactory.connect(
                    modelName = config.modelName,
                    apiKey = config.apiKey,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val isAuthError = isAuthFailure(e)
                val message = if (isAuthError) {
                    "Authentication failed: invalid or unauthorized API key"
                } else {
                    e.message ?: "Failed to connect to Grok Realtime"
                }
                _events.emit(
                    VoiceSessionEvent.Error(
                        message = message,
                        isRecoverable = !isAuthError,
                        cause = e,
                    ),
                )
                _events.emit(VoiceSessionEvent.Disconnected(reason = message))
                return
            }
        }

        val sentConfig = sendJsonSafely(openedSocket, grokJson.encodeToString(config.toGrokSessionUpdateEvent()))
        if (!sentConfig) {
            openedSocket.close("Failed to send session.update")
            _events.emit(
                VoiceSessionEvent.Error(
                    message = "Failed to initialize Grok session configuration",
                    isRecoverable = true,
                ),
            )
            _events.emit(VoiceSessionEvent.Disconnected(reason = "Session initialization failed"))
            return
        }

        lifecycleMutex.withLock {
            socket = openedSocket
            isConnected = true
            isAssistantSpeaking = false
            val scope = CoroutineScope(SupervisorJob() + dispatcher)
            sessionScope = scope
            readerJob = scope.launch {
                readIncomingFrames(openedSocket)
            }
        }

        _events.emit(VoiceSessionEvent.Connected)
    }

    override suspend fun disconnect() {
        val activeSocket: GrokRealtimeSocket?
        val activeScope: CoroutineScope?
        val wasConnected: Boolean

        lifecycleMutex.withLock {
            wasConnected = isConnected
            if (!wasConnected && socket == null && sessionScope == null) {
                return
            }
            isConnected = false
            isAssistantSpeaking = false
            activeSocket = socket
            activeScope = sessionScope
            socket = null
            sessionScope = null
            readerJob = null
        }

        activeScope?.cancel()
        activeSocket?.close("Disconnected by client")

        if (wasConnected) {
            _events.emit(VoiceSessionEvent.Disconnected(reason = "Disconnected by client"))
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    override suspend fun sendAudioChunk(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        val activeSocket = socket ?: return
        if (!isConnected) return

        val encodedAudio = Base64.encode(pcmBytes)
        val payload = grokJson.encodeToString(GrokInputAudioBufferAppendEvent(audio = encodedAudio))
        sendJsonSafely(activeSocket, payload)
    }

    override suspend fun submitToolResult(result: ToolCallResult) {
        val activeSocket = socket ?: return
        if (!isConnected) return

        val itemCreate = GrokConversationItemCreateEvent(
            item = GrokFunctionCallOutputItem(
                callId = result.callId,
                output = result.outputJson,
            ),
        )
        sendMutex.withLock {
            if (!isConnected) return
            try {
                activeSocket.sendText(grokJson.encodeToString(itemCreate))
                activeSocket.sendText(grokJson.encodeToString(GrokResponseCreateEvent()))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Reader loop handles socket closure/error reporting.
            }
        }
    }

    override suspend fun interrupt() {
        val activeSocket = socket ?: return
        if (!isConnected) return

        sendJsonSafely(activeSocket, grokJson.encodeToString(GrokResponseCancelEvent()))
        if (isAssistantSpeaking) {
            isAssistantSpeaking = false
            _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
        }
    }

    private suspend fun readIncomingFrames(activeSocket: GrokRealtimeSocket) {
        var disconnectReason: String? = null
        try {
            activeSocket.incomingTextFrames.collect { rawJson ->
                handleRawServerFrame(activeSocket, rawJson)
            }
            disconnectReason = "Connection closed by server"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (isConnected) {
                val message = e.message ?: "WebSocket connection dropped"
                disconnectReason = message
                _events.emit(
                    VoiceSessionEvent.Error(
                        message = message,
                        isRecoverable = true,
                        cause = e,
                    ),
                )
            }
        } finally {
            val shouldEmitDisconnected = lifecycleMutex.withLock {
                if (isConnected) {
                    isConnected = false
                    isAssistantSpeaking = false
                    socket = null
                    sessionScope = null
                    readerJob = null
                    true
                } else {
                    false
                }
            }
            if (shouldEmitDisconnected) {
                activeSocket.close(disconnectReason ?: "Connection closed")
                _events.emit(VoiceSessionEvent.Disconnected(reason = disconnectReason))
            }
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun handleRawServerFrame(
        activeSocket: GrokRealtimeSocket,
        rawJson: String,
    ) {
        val event = try {
            parseGrokServerEvent(rawJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _events.emit(
                VoiceSessionEvent.Error(
                    message = "Malformed Grok event payload: ${e.message ?: "parse error"}",
                    isRecoverable = true,
                    cause = e,
                ),
            )
            return
        }

        when (event) {
            is GrokServerEvent.AudioDelta -> {
                val pcmBytes = try {
                    Base64.decode(event.deltaBase64)
                } catch (e: IllegalArgumentException) {
                    _events.emit(
                        VoiceSessionEvent.Error(
                            message = "Invalid base64 audio delta",
                            isRecoverable = true,
                            cause = e,
                        ),
                    )
                    return
                }
                if (!isAssistantSpeaking) {
                    isAssistantSpeaking = true
                    _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = true))
                }
                _events.emit(VoiceSessionEvent.AudioOutputChunk(pcmBytes))
            }

            is GrokServerEvent.AudioDone -> {
                if (isAssistantSpeaking) {
                    isAssistantSpeaking = false
                    _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
                }
            }

            is GrokServerEvent.ResponseDone -> {
                if (isAssistantSpeaking) {
                    isAssistantSpeaking = false
                    _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
                }
                event.usage?.let { _events.emit(it) }
            }

            GrokServerEvent.SpeechStarted -> {
                _events.emit(VoiceSessionEvent.UserSpeechStarted)
                if (isAssistantSpeaking) {
                    isAssistantSpeaking = false
                    _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
                    sendJsonSafely(activeSocket, grokJson.encodeToString(GrokResponseCancelEvent()))
                }
            }

            GrokServerEvent.SpeechStopped -> {
                _events.emit(VoiceSessionEvent.UserSpeechStopped)
            }

            is GrokServerEvent.FunctionCallDone -> {
                _events.emit(
                    VoiceSessionEvent.ToolCallRequested(
                        ToolCallRequest(
                            callId = event.callId,
                            name = event.name,
                            argumentsJson = event.argumentsJson,
                        ),
                    ),
                )
            }

            is GrokServerEvent.TranscriptCompleted -> {
                val text = event.transcript.trim()
                if (text.isNotEmpty()) {
                    _events.emit(
                        VoiceSessionEvent.TranscriptReceived(
                            role = event.role,
                            text = text,
                        ),
                    )
                }
            }

            is GrokServerEvent.Error -> {
                val isAuth = isAuthErrorPayload(event)
                _events.emit(
                    VoiceSessionEvent.Error(
                        message = event.message,
                        isRecoverable = !isAuth,
                    ),
                )
            }

            is GrokServerEvent.Unknown -> Unit
        }
    }

    private suspend fun sendJsonSafely(
        targetSocket: GrokRealtimeSocket,
        jsonText: String,
    ): Boolean = sendMutex.withLock {
        try {
            targetSocket.sendText(jsonText)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        }
    }

    private fun isAuthFailure(error: Throwable): Boolean {
        if (error is ResponseException) {
            val status = error.response.status.value
            if (status == 401 || status == 403) return true
        }
        val msg = error.message.orEmpty().lowercase()
        return msg.contains("401") ||
            msg.contains("403") ||
            msg.contains("unauthorized") ||
            msg.contains("forbidden")
    }

    private fun isAuthErrorPayload(event: GrokServerEvent.Error): Boolean {
        val combined = listOfNotNull(event.code, event.errorType, event.message)
            .joinToString(" ")
            .lowercase()
        return combined.contains("invalid_api_key") ||
            combined.contains("unauthorized") ||
            combined.contains("authentication") ||
            combined.contains("401") ||
            combined.contains("403")
    }
}
