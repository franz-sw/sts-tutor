package de.franzsw.ststutor.livetutor.domain

import de.franzsw.ststutor.core.pricing.CostCalculator
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.Instant

class TutorSessionController(
    private val settingsPort: TutorSettingsPort,
    private val vocabularyPort: TutorVocabularyPort,
    private val providerRegistry: ProviderRegistry,
    private val audioController: AudioController,
    private val promptBuilder: TutorPromptBuilder,
    private val toolExecutor: TutorToolExecutor,
    private val usagePort: TutorUsagePort? = null,
    private val nowProvider: () -> Instant = { Clock.System.now() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val stopGraceTimeoutMs: Long = DEFAULT_STOP_GRACE_TIMEOUT_MS,
) {
    private val _uiState = MutableStateFlow(TutorSessionUiState())
    val uiState: StateFlow<TutorSessionUiState> = _uiState.asStateFlow()

    private var currentSession: RealtimeVoiceSession? = null
    private var sessionJob: Job? = null
    private var connectedAt: Instant? = null
    private var activeSessionProviderId: String? = null
    private var activeSessionModel: String? = null
    private var hadSpeechActivity: Boolean = false
    private var pendingTranscriptSignal: CompletableDeferred<Unit>? = null

    suspend fun start(previousSessionSummary: String? = null) {
        val currentState = _uiState.value.connectionState
        if (currentState == TutorConnectionState.CONNECTING || currentState == TutorConnectionState.CONNECTED) {
            return
        }

        _uiState.value = TutorSessionUiState(
            connectionState = TutorConnectionState.CONNECTING,
            isMuted = audioController.isMuted.value,
        )
        hadSpeechActivity = false
        pendingTranscriptSignal = null

        val settings = try {
            settingsPort.getCurrentSettings()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    connectionState = TutorConnectionState.ERROR,
                    errorMessage = e.message ?: "Failed to load tutor settings.",
                )
            }
            return
        }

        val validationError = validateSettings(settings)
        if (validationError != null) {
            _uiState.update {
                it.copy(
                    connectionState = TutorConnectionState.ERROR,
                    errorMessage = validationError,
                )
            }
            return
        }

        val provider = providerRegistry.getProvider(settings.providerId)
        if (provider == null) {
            _uiState.update {
                it.copy(
                    connectionState = TutorConnectionState.ERROR,
                    errorMessage = "Speech-to-speech provider '${settings.providerId}' is not available.",
                )
            }
            return
        }

        val vocabulary = if (settings.includeVocabularyInSession) {
            try {
                vocabularyPort.getSessionVocabulary(settings.targetLanguage)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                TutorSessionVocabulary()
            }
        } else {
            TutorSessionVocabulary()
        }

        val instructions = promptBuilder.build(
            settings = settings,
            vocabulary = vocabulary,
            previousSessionSummary = previousSessionSummary,
        )
        val session = provider.createSession(
            VoiceSessionConfig(
                modelName = settings.modelName,
                apiKey = settings.apiKey.orEmpty(),
                systemInstructions = instructions,
                language = settings.targetLanguage,
                tools = TutorTools.definitionsFor(settings.includeVocabularyInSession),
                reasoningEffort = settings.reasoningEffort,
            ),
        )
        currentSession = session
        activeSessionProviderId = settings.providerId
        activeSessionModel = settings.modelName
        connectedAt = null

        val job = SupervisorJob(scope.coroutineContext[Job])
        sessionJob = job
        val sessionScope = CoroutineScope(scope.coroutineContext + job)

        sessionScope.launch(start = CoroutineStart.UNDISPATCHED) {
            session.events.collect { event ->
                handleSessionEvent(
                    event = event,
                    session = session,
                    settings = settings,
                    sessionScope = sessionScope,
                )
            }
        }

        sessionScope.launch(start = CoroutineStart.UNDISPATCHED) {
            audioController.capturedChunks.collect { chunk ->
                if (!_uiState.value.isMuted && currentSession === session) {
                    session.sendAudioChunk(chunk)
                }
            }
        }

        try {
            audioController.start()
            session.connect()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            teardownResources(session)
            _uiState.update {
                it.copy(
                    connectionState = TutorConnectionState.ERROR,
                    isAssistantSpeaking = false,
                    isUserSpeaking = false,
                    errorMessage = e.message ?: "Failed to start tutoring session.",
                )
            }
        }
    }

    suspend fun stop() {
        val session = currentSession
        val wasConnected = connectedAt != null
        val shouldWaitForTranscript = session != null && wasConnected && hadSpeechActivity && stopGraceTimeoutMs > 0L
        if (shouldWaitForTranscript) {
            val signal = CompletableDeferred<Unit>()
            pendingTranscriptSignal = signal
            _uiState.update {
                it.copy(
                    connectionState = TutorConnectionState.DISCONNECTED,
                    isAssistantSpeaking = false,
                    isUserSpeaking = false,
                    sessionStartedAtEpochMs = null,
                    hasEndedSession = true,
                    isFinalizingTranscript = true,
                )
            }
            withContext(NonCancellable) {
                try {
                    audioController.stop()
                } catch (_: Throwable) {
                }
            }
            withTimeoutOrNull(stopGraceTimeoutMs) {
                signal.await()
            }
            if (pendingTranscriptSignal === signal) {
                pendingTranscriptSignal = null
            }
        } else {
            pendingTranscriptSignal = null
        }

        teardownResources(session)
        _uiState.update {
            it.copy(
                connectionState = TutorConnectionState.DISCONNECTED,
                isAssistantSpeaking = false,
                isUserSpeaking = false,
                sessionStartedAtEpochMs = null,
                hasEndedSession = it.hasEndedSession || wasConnected,
                isFinalizingTranscript = false,
            )
        }
    }

    fun setMuted(muted: Boolean) {
        audioController.setMuted(muted)
        _uiState.update { it.copy(isMuted = muted) }
    }

    fun toggleMute() {
        setMuted(!_uiState.value.isMuted)
    }

    suspend fun interruptAssistant() {
        audioController.flushPlayback()
        currentSession?.interrupt()
        _uiState.update { it.copy(isAssistantSpeaking = false) }
    }

    private suspend fun handleSessionEvent(
        event: VoiceSessionEvent,
        session: RealtimeVoiceSession,
        settings: TutorSessionSettings,
        sessionScope: CoroutineScope,
    ) {
        if (currentSession !== session) return

        when (event) {
            is VoiceSessionEvent.Connected -> {
                if (connectedAt == null) {
                    val now = nowProvider()
                    connectedAt = now
                    _uiState.update { it.copy(sessionStartedAtEpochMs = now.toEpochMilliseconds()) }
                }
                _uiState.update {
                    it.copy(
                        connectionState = TutorConnectionState.CONNECTED,
                        errorMessage = null,
                    )
                }
            }

            is VoiceSessionEvent.Disconnected -> {
                val wasConnected = connectedAt != null
                pendingTranscriptSignal?.cancel()
                pendingTranscriptSignal = null
                teardownResources(session)
                _uiState.update {
                    it.copy(
                        connectionState = TutorConnectionState.DISCONNECTED,
                        isAssistantSpeaking = false,
                        isUserSpeaking = false,
                        sessionStartedAtEpochMs = null,
                        hasEndedSession = it.hasEndedSession || wasConnected,
                        isFinalizingTranscript = false,
                    )
                }
            }

            is VoiceSessionEvent.AudioOutputChunk -> {
                audioController.playAudioChunk(event.pcmBytes)
            }

            is VoiceSessionEvent.UsageReported -> {
                val turnMetrics = UsageMetrics(
                    inputTokens = event.inputTokens,
                    outputTokens = event.outputTokens,
                    audioInputTokens = event.audioInputTokens,
                    audioOutputTokens = event.audioOutputTokens,
                )
                val providerId = activeSessionProviderId.orEmpty()
                val modelName = activeSessionModel.orEmpty()
                val computedCost = usagePort?.computeStsCostUsd(
                    providerId = providerId,
                    modelName = modelName,
                    metrics = turnMetrics,
                    reportedCostUsd = event.costUsd,
                ) ?: CostCalculator.calculateCostUsd(
                    modelId = modelName,
                    metrics = turnMetrics,
                    reportedCostUsd = event.costUsd,
                )
                val withCost = turnMetrics.copy(costUsd = computedCost ?: 0.0)
                _uiState.update { state ->
                    state.copy(sessionUsage = state.sessionUsage + withCost)
                }
            }

            is VoiceSessionEvent.UserSpeechStarted -> {
                hadSpeechActivity = true
                audioController.flushPlayback()
                _uiState.update {
                    it.copy(
                        isUserSpeaking = true,
                        isAssistantSpeaking = false,
                    )
                }
            }

            is VoiceSessionEvent.UserSpeechStopped -> {
                hadSpeechActivity = true
                _uiState.update {
                    it.copy(isUserSpeaking = false)
                }
            }

            is VoiceSessionEvent.AssistantSpeakingStateChanged -> {
                if (event.isSpeaking) {
                    hadSpeechActivity = true
                }
                _uiState.update {
                    it.copy(isAssistantSpeaking = event.isSpeaking)
                }
            }

            is VoiceSessionEvent.ToolCallRequested -> {
                sessionScope.launch {
                    val result = toolExecutor.execute(
                        request = event.request,
                        settings = settings,
                        onMinorIssue = { issue ->
                            _uiState.update { state ->
                                state.copy(minorIssues = state.minorIssues + issue)
                            }
                        },
                        onVocabularyActivity = { notification ->
                            _uiState.update { state ->
                                state.copy(vocabularyNotifications = state.vocabularyNotifications + notification)
                            }
                        },
                    )
                    if (currentSession === session) {
                        session.submitToolResult(result)
                    }
                }
            }

            is VoiceSessionEvent.TranscriptReceived -> {
                val trimmed = event.text.trim()
                if (trimmed.isNotEmpty()) {
                    hadSpeechActivity = true
                    _uiState.update {
                        it.copy(
                            transcript = it.transcript + TranscriptTurn(role = event.role, text = trimmed),
                        )
                    }
                    pendingTranscriptSignal?.complete(Unit)
                }
            }

            is VoiceSessionEvent.Error -> {
                if (event.isRecoverable) {
                    _uiState.update {
                        it.copy(errorMessage = event.message)
                    }
                } else {
                    val wasConnected = connectedAt != null
                    pendingTranscriptSignal?.cancel()
                    pendingTranscriptSignal = null
                    teardownResources(session)
                    _uiState.update {
                        it.copy(
                            connectionState = TutorConnectionState.DISCONNECTED,
                            isAssistantSpeaking = false,
                            isUserSpeaking = false,
                            errorMessage = event.message,
                            sessionStartedAtEpochMs = null,
                            hasEndedSession = it.hasEndedSession || wasConnected,
                            isFinalizingTranscript = false,
                        )
                    }
                }
            }
        }
    }

    private suspend fun teardownResources(session: RealtimeVoiceSession?) {
        val startedAt = if (currentSession === session || session == null) connectedAt else null
        val providerId = if (currentSession === session || session == null) activeSessionProviderId else null
        val model = if (currentSession === session || session == null) activeSessionModel else null
        if (currentSession === session || session == null) {
            connectedAt = null
            activeSessionProviderId = null
            activeSessionModel = null
        }
        if (currentSession === session) {
            currentSession = null
        }
        sessionJob?.cancel()
        sessionJob = null
        withContext(NonCancellable) {
            if (startedAt != null && !model.isNullOrBlank()) {
                val elapsedSeconds = (nowProvider() - startedAt).inWholeSeconds.coerceAtLeast(0L)
                val accumulated = _uiState.value.sessionUsage
                val durationCost = if (accumulated.totalTokens == 0L && elapsedSeconds > 0L) {
                    val durationOnly = UsageMetrics(seconds = elapsedSeconds)
                    usagePort?.computeStsCostUsd(
                        providerId = providerId.orEmpty(),
                        modelName = model,
                        metrics = durationOnly,
                        reportedCostUsd = null,
                    ) ?: CostCalculator.calculateCostUsd(
                        modelId = model,
                        metrics = durationOnly,
                    ) ?: 0.0
                } else {
                    0.0
                }
                val finalMetrics = accumulated.copy(
                    seconds = elapsedSeconds,
                    costUsd = accumulated.costUsd + durationCost,
                )
                if (!finalMetrics.isZero) {
                    _uiState.update { it.copy(sessionUsage = finalMetrics) }
                    try {
                        usagePort?.recordStsUsage(model, finalMetrics)
                    } catch (_: Throwable) {
                    }
                }
            }
            if (session != null) {
                try {
                    session.disconnect()
                } catch (_: Throwable) {
                }
            }
            try {
                audioController.stop()
            } catch (_: Throwable) {
            }
        }
    }

    private fun validateSettings(settings: TutorSessionSettings): String? = when {
        settings.targetLanguage.isBlank() -> "Target language is not configured."
        settings.userLanguage.isBlank() -> "User language is not configured."
        settings.providerId.isBlank() -> "Speech-to-speech provider is not configured."
        settings.modelName.isBlank() -> "Model name is not configured."
        settings.apiKey.isNullOrBlank() -> "Missing API key for provider '${settings.providerId}'."
        else -> null
    }

    companion object {
        const val DEFAULT_STOP_GRACE_TIMEOUT_MS = 1_500L
    }
}
