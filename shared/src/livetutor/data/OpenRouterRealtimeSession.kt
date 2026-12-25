package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.AudioFormat
import de.franzsw.ststutor.livetutor.domain.RealtimeVoiceSession
import de.franzsw.ststutor.livetutor.domain.ToolCallRequest
import de.franzsw.ststutor.livetutor.domain.ToolCallResult
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import de.franzsw.ststutor.livetutor.domain.VoiceSessionEvent
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLParameter
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.close
import io.ktor.websocket.readText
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
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal fun interface OpenRouterSocketFactory {
    suspend fun connect(modelName: String, apiKey: String): OpenAiRealtimeSocket
}

internal class KtorOpenRouterSocketFactory(
    private val httpClient: HttpClient,
) : OpenRouterSocketFactory {
    override suspend fun connect(modelName: String, apiKey: String): OpenAiRealtimeSocket {
        val url = "wss://openrouter.ai/api/alpha/realtime?model=${modelName.encodeURLParameter()}"
        val wsSession = httpClient.webSocketSession(urlString = url) {
            header(HttpHeaders.Authorization, "Bearer $apiKey")
        }
        return KtorOpenRouterRealtimeSocket(wsSession)
    }
}

private class KtorOpenRouterRealtimeSocket(
    private val session: WebSocketSession,
) : OpenAiRealtimeSocket {
    override val incomingTextFrames: Flow<String> = flow {
        for (frame in session.incoming) {
            if (frame is Frame.Text) {
                emit(frame.readText())
            }
        }
    }

    override suspend fun sendText(text: String) {
        session.send(Frame.Text(text))
    }

    override suspend fun close(reason: String) {
        session.close(CloseReason(CloseReason.Codes.NORMAL, reason))
    }
}

internal class OpenRouterRealtimeSession(
    private val config: VoiceSessionConfig,
    private val socketFactory: OpenRouterSocketFactory,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : RealtimeVoiceSession {

    private val _events = MutableSharedFlow<VoiceSessionEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: Flow<VoiceSessionEvent> = _events.asSharedFlow()

    private val lifecycleMutex = Mutex()
    private val sendMutex = Mutex()

    private var socket: OpenAiRealtimeSocket? = null
    private var sessionScope: CoroutineScope? = null
    private var readerJob: Job? = null
    private var isConnected: Boolean = false
    private var isAssistantSpeaking: Boolean = false

    override suspend fun connect() {
        if (config.audioFormat.sampleRateHz != AudioFormat.DEFAULT_SAMPLE_RATE_HZ ||
            config.audioFormat.channels != AudioFormat.DEFAULT_CHANNELS
        ) {
            val message =
                "Unsupported audio format for OpenRouter Realtime: " +
                    "${config.audioFormat.sampleRateHz} Hz, ${config.audioFormat.channels} ch " +
                    "(expected ${AudioFormat.DEFAULT_SAMPLE_RATE_HZ} Hz mono PCM16)"
            _events.emit(VoiceSessionEvent.Error(message = message, isRecoverable = false))
            _events.emit(VoiceSessionEvent.Disconnected(reason = message))
            return
        }

        val openedSocket: OpenAiRealtimeSocket = lifecycleMutex.withLock {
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
                    "Authentication failed: invalid or unauthorized OpenRouter API key"
                } else {
                    e.message ?: "Failed to connect to OpenRouter Realtime"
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

        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        lifecycleMutex.withLock {
            socket = openedSocket
            sessionScope = scope
            isConnected = true
        }

        try {
            val sessionUpdateJson = openRouterJson.encodeToString(buildOpenRouterSessionUpdateEvent(config))
            sendMutex.withLock {
                openedSocket.sendText(sessionUpdateJson)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            cleanupAndEmitDisconnected(
                reason = e.message ?: "Failed to send OpenRouter session configuration",
                error = VoiceSessionEvent.Error(
                    message = e.message ?: "Failed to configure OpenRouter Realtime session",
                    isRecoverable = true,
                    cause = e,
                ),
            )
            return
        }

        _events.emit(VoiceSessionEvent.Connected)

        val job = scope.launch {
            readLoop(openedSocket)
        }
        lifecycleMutex.withLock {
            readerJob = job
        }
    }

    override suspend fun disconnect() {
        val (activeSocket, activeScope, activeReaderJob) = lifecycleMutex.withLock {
            if (!isConnected && socket == null) return
            isConnected = false
            isAssistantSpeaking = false
            val s = socket
            val sc = sessionScope
            val rj = readerJob
            socket = null
            sessionScope = null
            readerJob = null
            Triple(s, sc, rj)
        }

        activeReaderJob?.cancel()
        try {
            activeSocket?.close()
        } catch (_: Throwable) {
        }
        activeScope?.cancel()
        _events.emit(VoiceSessionEvent.Disconnected(reason = null))
    }

    @OptIn(ExperimentalEncodingApi::class)
    override suspend fun sendAudioChunk(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        val activeSocket = lifecycleMutex.withLock {
            if (!isConnected) null else socket
        } ?: return

        val encoded = Base64.encode(pcmBytes)
        val payload = openRouterJson.encodeToString(OpenRouterInputAudioBufferAppendEvent(audio = encoded))
        sendJsonSafely(activeSocket, payload)
    }

    override suspend fun submitToolResult(result: ToolCallResult) {
        val activeSocket = lifecycleMutex.withLock {
            if (!isConnected) null else socket
        } ?: return

        val itemPayload = openRouterJson.encodeToString(
            OpenRouterConversationItemCreateEvent(
                item = OpenRouterFunctionCallOutputItem(
                    callId = result.callId,
                    output = result.outputJson,
                ),
            ),
        )
        sendJsonSafely(activeSocket, itemPayload)

        val responseCreatePayload = openRouterJson.encodeToString(OpenRouterResponseCreateEvent())
        sendJsonSafely(activeSocket, responseCreatePayload)
    }

    override suspend fun interrupt() {
        val activeSocket = lifecycleMutex.withLock {
            if (!isConnected) null else socket
        } ?: return

        if (isAssistantSpeaking) {
            isAssistantSpeaking = false
            _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
        }
        val cancelPayload = openRouterJson.encodeToString(OpenRouterResponseCancelEvent())
        sendJsonSafely(activeSocket, cancelPayload)
    }

    private suspend fun sendJsonSafely(activeSocket: OpenAiRealtimeSocket, payload: String) {
        try {
            sendMutex.withLock {
                activeSocket.sendText(payload)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            cleanupAndEmitDisconnected(
                reason = e.message ?: "WebSocket send failed",
                error = VoiceSessionEvent.Error(
                    message = e.message ?: "OpenRouter connection lost while sending data",
                    isRecoverable = true,
                    cause = e,
                ),
            )
        }
    }

    private suspend fun readLoop(activeSocket: OpenAiRealtimeSocket) {
        try {
            activeSocket.incomingTextFrames.collect { raw ->
                val event = runCatching { parseOpenRouterServerEvent(raw) }.getOrElse { parseErr ->
                    _events.emit(
                        VoiceSessionEvent.Error(
                            message = "Failed to parse OpenRouter server event: ${parseErr.message}",
                            isRecoverable = true,
                            cause = parseErr,
                        ),
                    )
                    return@collect
                }
                handleServerEvent(activeSocket, event)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            cleanupAndEmitDisconnected(
                reason = e.message ?: "WebSocket connection closed unexpectedly",
                error = VoiceSessionEvent.Error(
                    message = e.message ?: "OpenRouter connection error",
                    isRecoverable = true,
                    cause = e,
                ),
            )
            return
        }

        val stillConnected = lifecycleMutex.withLock { isConnected }
        if (stillConnected) {
            cleanupAndEmitDisconnected(
                reason = "Remote closed connection",
                error = VoiceSessionEvent.Error(
                    message = "OpenRouter connection closed unexpectedly",
                    isRecoverable = true,
                ),
            )
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun handleServerEvent(
        activeSocket: OpenAiRealtimeSocket,
        event: OpenRouterServerEvent,
    ) {
        when (event) {
            is OpenRouterServerEvent.AudioDelta -> {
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

            is OpenRouterServerEvent.AudioDone -> {
                if (isAssistantSpeaking) {
                    isAssistantSpeaking = false
                    _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
                }
            }

            is OpenRouterServerEvent.ResponseDone -> {
                if (isAssistantSpeaking) {
                    isAssistantSpeaking = false
                    _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
                }
                event.usage?.let { _events.emit(it) }
            }

            OpenRouterServerEvent.SpeechStarted -> {
                _events.emit(VoiceSessionEvent.UserSpeechStarted)
                if (isAssistantSpeaking) {
                    isAssistantSpeaking = false
                    _events.emit(VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false))
                    sendJsonSafely(activeSocket, openRouterJson.encodeToString(OpenRouterResponseCancelEvent()))
                }
            }

            OpenRouterServerEvent.SpeechStopped -> {
                _events.emit(VoiceSessionEvent.UserSpeechStopped)
            }

            is OpenRouterServerEvent.FunctionCallDone -> {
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

            is OpenRouterServerEvent.TranscriptCompleted -> {
                val trimmed = event.transcript.trim()
                if (trimmed.isNotEmpty()) {
                    _events.emit(
                        VoiceSessionEvent.TranscriptReceived(
                            role = event.role,
                            text = trimmed,
                        ),
                    )
                }
            }

            is OpenRouterServerEvent.Error -> {
                val recoverable = !isAuthErrorCode(event.code, event.errorType, event.message)
                _events.emit(
                    VoiceSessionEvent.Error(
                        message = event.message,
                        isRecoverable = recoverable,
                    ),
                )
                if (!recoverable) {
                    cleanupAndEmitDisconnected(reason = event.message, error = null)
                }
            }

            is OpenRouterServerEvent.Unknown -> Unit
        }
    }

    private suspend fun cleanupAndEmitDisconnected(
        reason: String?,
        error: VoiceSessionEvent.Error?,
    ) {
        val (activeSocket, activeScope, wasConnected) = lifecycleMutex.withLock {
            val was = isConnected
            isConnected = false
            isAssistantSpeaking = false
            val s = socket
            val sc = sessionScope
            socket = null
            sessionScope = null
            readerJob = null
            Triple(s, sc, was)
        }
        if (!wasConnected && activeSocket == null) return

        try {
            activeSocket?.close()
        } catch (_: Throwable) {
        }
        activeScope?.cancel()
        if (error != null) {
            _events.emit(error)
        }
        _events.emit(VoiceSessionEvent.Disconnected(reason = reason))
    }

    private fun isAuthFailure(error: Throwable): Boolean {
        if (error is ResponseException) {
            val status = error.response.status.value
            if (status == 401 || status == 403) return true
        }
        val msg = error.message?.lowercase().orEmpty()
        return "401" in msg || "403" in msg || "unauthorized" in msg || "forbidden" in msg
    }

    private fun isAuthErrorCode(code: String?, type: String?, message: String): Boolean {
        val combined = listOfNotNull(code, type, message).joinToString(" ").lowercase()
        return "auth" in combined ||
            "unauthorized" in combined ||
            "invalid_api_key" in combined ||
            "401" in combined ||
            "403" in combined
    }
}
