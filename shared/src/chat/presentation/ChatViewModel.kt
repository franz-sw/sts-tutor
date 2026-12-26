package de.franzsw.ststutor.chat.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.franzsw.ststutor.chat.domain.ChatAudioPlayer
import de.franzsw.ststutor.chat.domain.ChatAudioRecorder
import de.franzsw.ststutor.chat.domain.ChatAudioStorage
import de.franzsw.ststutor.chat.domain.ChatHistoryMessage
import de.franzsw.ststutor.chat.domain.ChatMessage
import de.franzsw.ststutor.chat.domain.ChatSettings
import de.franzsw.ststutor.chat.domain.ChatSettingsPort
import de.franzsw.ststutor.chat.domain.ChatSession
import de.franzsw.ststutor.chat.domain.ChatSessionRepository
import de.franzsw.ststutor.chat.domain.ChatTurnOrchestrator
import de.franzsw.ststutor.chat.domain.ChatTurnStage
import de.franzsw.ststutor.chat.domain.ChatUsagePort
import de.franzsw.ststutor.chat.domain.RecordedAudioClip
import de.franzsw.ststutor.core.presentation.platform.ToastDuration
import de.franzsw.ststutor.core.presentation.platform.ToastManager
import de.franzsw.ststutor.core.presentation.platform.ToastType
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Clock

class ChatViewModel(
    private val settingsPort: ChatSettingsPort,
    private val sessionRepository: ChatSessionRepository,
    private val turnOrchestrator: ChatTurnOrchestrator,
    private val audioRecorder: ChatAudioRecorder,
    private val audioPlayer: ChatAudioPlayer,
    private val audioStorage: ChatAudioStorage,
    private val usagePort: ChatUsagePort? = null,
    private val toastManager: ToastManager = ToastManager(),
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var latestSettings: ChatSettings? = null
    private var idCounter = 0L
    private var recordingTimerJob: Job? = null
    private var pendingUserMessageId: String? = null
    private var pendingResend: PendingTurn? = null

    init {
        audioStorage.cleanupEphemeralAudio()

        viewModelScope.launch {
            settingsPort.observeSettings().collect { settings ->
                latestSettings = settings
                _uiState.update { current ->
                    current.copy(
                        isReadyForChat = settings.isReadyForChat,
                        includeVocabulary = settings.includeVocabulary,
                        saveSessionPermanently = settings.saveSessionPermanently,
                        targetLanguage = settings.targetLanguage,
                        cefrLevelCode = settings.cefrLevelCode,
                        autoPlayReplies = settings.autoPlayReplies,
                    )
                }
            }
        }

        viewModelScope.launch {
            sessionRepository.observeSessions().collect { sessions ->
                _uiState.update { current ->
                    current.copy(savedSessions = sessions)
                }
            }
        }

        viewModelScope.launch {
            audioPlayer.playbackState.collect { playback ->
                _uiState.update { current ->
                    current.copy(playbackState = playback)
                }
            }
        }

        usagePort?.let { port ->
            viewModelScope.launch {
                port.observeDailyUsage().collect { daily ->
                    _uiState.update { current ->
                        current.copy(dailyUsage = daily)
                    }
                }
            }
        }
    }

    fun onAction(action: ChatAction) {
        when (action) {
            is ChatAction.ToggleIncludeVocabulary -> {
                viewModelScope.launch {
                    settingsPort.updateIncludeVocabulary(action.enabled)
                }
            }

            is ChatAction.ToggleSaveSessionPermanently -> {
                viewModelScope.launch {
                    settingsPort.updateSaveSessionPermanently(action.enabled)
                }
            }

            ChatAction.StartNewSession -> startNewSession()

            is ChatAction.OpenSavedSession -> openSavedSession(action.sessionId)

            is ChatAction.RequestDeleteSession -> {
                _uiState.update { it.copy(pendingDeleteSessionId = action.sessionId) }
            }

            ChatAction.DismissDeleteSession -> {
                _uiState.update { it.copy(pendingDeleteSessionId = null) }
            }

            ChatAction.ConfirmDeleteSession -> confirmDeleteSession()

            ChatAction.ExitActiveSession -> exitActiveSession()

            ChatAction.StartRecording -> startRecording()

            ChatAction.StopAndSendRecording -> stopAndSendRecording()

            ChatAction.CancelRecording -> cancelRecording()

            ChatAction.OpenKeyboardInput -> {
                _uiState.update { it.copy(isKeyboardInputVisible = true) }
            }

            ChatAction.CloseKeyboardInput -> {
                _uiState.update { it.copy(isKeyboardInputVisible = false) }
            }

            is ChatAction.UpdateTextDraft -> {
                _uiState.update { it.copy(textDraft = action.value) }
            }

            ChatAction.SendTextMessage -> sendTextMessage()

            ChatAction.ResendLastTurn -> resendLastTurn()

            is ChatAction.TogglePlayPause -> {
                viewModelScope.launch {
                    audioPlayer.togglePlayPause(action.messageId, action.audioPath)
                }
            }

            is ChatAction.ToggleTranscriptExpanded -> {
                _uiState.update { current ->
                    val next = if (action.messageId in current.expandedTranscriptIds) {
                        current.expandedTranscriptIds - action.messageId
                    } else {
                        current.expandedTranscriptIds + action.messageId
                    }
                    current.copy(expandedTranscriptIds = next)
                }
            }
        }
    }

    private fun startNewSession() {
        clearPendingResend()
        viewModelScope.launch {
            val settings = latestSettings ?: settingsPort.getCurrentSettings()
            val now = nowEpochMs()
            val session = ChatSession(
                id = nextId("session"),
                title = "New Session",
                targetLanguage = settings.targetLanguage,
                includeVocabulary = settings.includeVocabulary,
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            if (settings.saveSessionPermanently) {
                sessionRepository.createSession(session)
            }
            _uiState.update {
                it.copy(
                    activeSession = session,
                    isActiveSessionPermanent = settings.saveSessionPermanently,
                    messages = emptyList(),
                    expandedTranscriptIds = emptySet(),
                    isKeyboardInputVisible = false,
                    textDraft = "",
                    turnErrorMessage = null,
                    canResendLastTurn = false,
                    sessionUsage = UsageMetrics(),
                )
            }
        }
    }

    private fun openSavedSession(sessionId: String) {
        clearPendingResend()
        viewModelScope.launch {
            val session = sessionRepository.getSession(sessionId) ?: return@launch
            val messages = sessionRepository.getMessages(sessionId)
            _uiState.update {
                it.copy(
                    activeSession = session,
                    isActiveSessionPermanent = true,
                    messages = messages,
                    expandedTranscriptIds = emptySet(),
                    isKeyboardInputVisible = false,
                    textDraft = "",
                    turnErrorMessage = null,
                    canResendLastTurn = false,
                    sessionUsage = UsageMetrics(),
                )
            }
        }
    }

    private fun confirmDeleteSession() {
        val sessionId = _uiState.value.pendingDeleteSessionId ?: return
        _uiState.update { it.copy(pendingDeleteSessionId = null) }
        viewModelScope.launch {
            sessionRepository.deleteSession(sessionId)
            audioStorage.deleteSessionAudio(sessionId, permanent = true)
        }
    }

    private fun exitActiveSession() {
        clearPendingResend()
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        val active = _uiState.value.activeSession
        val wasPermanent = _uiState.value.isActiveSessionPermanent
        val wasRecording = _uiState.value.isRecording

        _uiState.update {
            it.copy(
                activeSession = null,
                isActiveSessionPermanent = false,
                messages = emptyList(),
                turnStage = ChatTurnStage.IDLE,
                expandedTranscriptIds = emptySet(),
                isRecording = false,
                recordingElapsedMs = 0L,
                isKeyboardInputVisible = false,
                textDraft = "",
                turnErrorMessage = null,
                canResendLastTurn = false,
            )
        }

        viewModelScope.launch {
            audioPlayer.stop()
            if (wasRecording) {
                audioRecorder.cancelRecording()
            }
            if (!wasPermanent && active != null) {
                audioStorage.deleteSessionAudio(active.id, permanent = false)
            }
        }
    }

    private fun startRecording() {
        val state = _uiState.value
        val session = state.activeSession ?: return
        if (state.isRecording || state.turnStage != ChatTurnStage.IDLE || !state.isReadyForChat) return

        clearPendingResend()
        _uiState.update { it.copy(turnErrorMessage = null, canResendLastTurn = false) }

        val messageId = nextId("msg")
        pendingUserMessageId = messageId
        val outputPath = audioStorage.createUserAudioPath(
            sessionId = session.id,
            messageId = messageId,
            permanent = state.isActiveSessionPermanent,
        )

        viewModelScope.launch {
            val started = audioRecorder.startRecording(outputPath)
            if (started.isSuccess) {
                _uiState.update {
                    it.copy(
                        isRecording = true,
                        recordingElapsedMs = 0L,
                    )
                }
                startRecordingTimer()
            } else {
                pendingUserMessageId = null
                toastManager.show(
                    message = started.exceptionOrNull()?.message ?: "Could not start recording.",
                    duration = ToastDuration.Long,
                    type = ToastType.Error,
                )
            }
        }
    }

    private fun stopAndSendRecording() {
        val state = _uiState.value
        val session = state.activeSession ?: return
        if (!state.isRecording) return

        recordingTimerJob?.cancel()
        recordingTimerJob = null
        val userMsgId = pendingUserMessageId ?: nextId("msg")
        pendingUserMessageId = null

        _uiState.update {
            it.copy(
                isRecording = false,
                recordingElapsedMs = 0L,
            )
        }

        viewModelScope.launch {
            val clipResult = audioRecorder.stopRecording()
            val clip = clipResult.getOrElse { error ->
                toastManager.show(
                    message = error.message ?: "Failed to capture recording.",
                    duration = ToastDuration.Long,
                    type = ToastType.Error,
                )
                return@launch
            }

            pendingResend = PendingTurn(
                userMessageId = userMsgId,
                sessionId = session.id,
                clip = clip,
                userText = null,
            )

            val settings = latestSettings ?: settingsPort.getCurrentSettings()
            val historySnapshot = _uiState.value.messages.map {
                ChatHistoryMessage(role = it.role, text = it.text)
            }
            val isFirstUserMessage = _uiState.value.messages.isEmpty()

            val result = runTurn {
                turnOrchestrator.submitVoiceTurn(
                    session = session,
                    isPermanent = state.isActiveSessionPermanent,
                    isFirstUserMessage = isFirstUserMessage,
                    history = historySnapshot,
                    userMessageId = userMsgId,
                    agentMessageId = nextId("msg"),
                    recordedClip = clip,
                    settings = settings,
                    onStageChanged = { stage ->
                        _uiState.update { it.copy(turnStage = stage) }
                    },
                    onUserMessageCreated = { userMessage ->
                        appendUserMessage(userMessage)
                    },
                )
            }

            result.onSuccess { agentMessage ->
                pendingResend = null
                handleTurnSuccess(agentMessage, settings)
            }.onFailure { error ->
                handleTurnFailure(error, "Voice turn failed.")
            }
        }
    }

    private fun cancelRecording() {
        if (!_uiState.value.isRecording) return
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        pendingUserMessageId = null
        _uiState.update {
            it.copy(
                isRecording = false,
                recordingElapsedMs = 0L,
            )
        }
        viewModelScope.launch {
            audioRecorder.cancelRecording()
        }
    }

    private fun sendTextMessage() {
        val state = _uiState.value
        val session = state.activeSession ?: return
        val draft = state.textDraft.trim()
        if (draft.isEmpty() || state.turnStage != ChatTurnStage.IDLE || !state.isReadyForChat) return

        // A fresh send abandons any previously failed turn (its user message, if
        // already created, stays in history).
        clearPendingResend()
        _uiState.update {
            it.copy(
                textDraft = "",
                isKeyboardInputVisible = false,
                turnErrorMessage = null,
                canResendLastTurn = false,
            )
        }

        viewModelScope.launch {
            val userMsgId = nextId("msg")
            pendingResend = PendingTurn(
                userMessageId = userMsgId,
                sessionId = session.id,
                clip = null,
                userText = draft,
            )

            val settings = latestSettings ?: settingsPort.getCurrentSettings()
            val historySnapshot = _uiState.value.messages.map {
                ChatHistoryMessage(role = it.role, text = it.text)
            }
            val isFirstUserMessage = _uiState.value.messages.isEmpty()

            val result = runTurn {
                turnOrchestrator.submitTextTurn(
                    session = session,
                    isPermanent = state.isActiveSessionPermanent,
                    isFirstUserMessage = isFirstUserMessage,
                    history = historySnapshot,
                    userMessageId = userMsgId,
                    agentMessageId = nextId("msg"),
                    userText = draft,
                    settings = settings,
                    onStageChanged = { stage ->
                        _uiState.update { it.copy(turnStage = stage) }
                    },
                    onUserMessageCreated = { userMessage ->
                        appendUserMessage(userMessage)
                    },
                )
            }

            result.onSuccess { agentMessage ->
                pendingResend = null
                handleTurnSuccess(agentMessage, settings)
            }.onFailure { error ->
                handleTurnFailure(error, "Failed to send message.")
            }
        }
    }

    private fun resendLastTurn() {
        val state = _uiState.value
        val session = state.activeSession ?: return
        val pending = pendingResend ?: return
        if (state.turnStage != ChatTurnStage.IDLE || !state.isReadyForChat) return
        if (pending.sessionId != session.id) {
            clearPendingResend()
            return
        }

        _uiState.update { it.copy(turnErrorMessage = null, canResendLastTurn = false) }

        viewModelScope.launch {
            val settings = latestSettings ?: settingsPort.getCurrentSettings()
            val clip = pending.clip
            val result = if (clip != null && pending.userText == null) {
                // STT never succeeded: re-run the voice turn with the retained clip.
                val historySnapshot = _uiState.value.messages.map {
                    ChatHistoryMessage(role = it.role, text = it.text)
                }
                runTurn {
                    turnOrchestrator.submitVoiceTurn(
                        session = session,
                        isPermanent = state.isActiveSessionPermanent,
                        isFirstUserMessage = _uiState.value.messages.isEmpty(),
                        history = historySnapshot,
                        userMessageId = pending.userMessageId,
                        agentMessageId = nextId("msg"),
                        recordedClip = clip,
                        settings = settings,
                        onStageChanged = { stage ->
                            _uiState.update { it.copy(turnStage = stage) }
                        },
                        onUserMessageCreated = { userMessage ->
                            appendUserMessage(userMessage)
                        },
                    )
                }
            } else {
                // User message already exists: only agent + TTS are retried. The
                // history excludes it because the provider appends userText itself.
                val existing = _uiState.value.messages.firstOrNull { it.id == pending.userMessageId }
                val userText = pending.userText ?: existing?.text
                if (userText.isNullOrBlank()) {
                    clearPendingResend()
                    _uiState.update { it.copy(turnStage = ChatTurnStage.IDLE) }
                    return@launch
                }
                if (existing == null && clip == null) {
                    // Text turn rejected before its user message was created (e.g.
                    // incomplete settings): re-run the full text turn so the user
                    // message is created exactly once.
                    val historySnapshot = _uiState.value.messages.map {
                        ChatHistoryMessage(role = it.role, text = it.text)
                    }
                    runTurn {
                        turnOrchestrator.submitTextTurn(
                            session = session,
                            isPermanent = state.isActiveSessionPermanent,
                            isFirstUserMessage = _uiState.value.messages.isEmpty(),
                            history = historySnapshot,
                            userMessageId = pending.userMessageId,
                            agentMessageId = nextId("msg"),
                            userText = userText,
                            settings = settings,
                            onStageChanged = { stage ->
                                _uiState.update { it.copy(turnStage = stage) }
                            },
                            onUserMessageCreated = { userMessage ->
                                appendUserMessage(userMessage)
                            },
                        )
                    }
                } else {
                    val historySnapshot = _uiState.value.messages
                        .filter { it.id != pending.userMessageId }
                        .map { ChatHistoryMessage(role = it.role, text = it.text) }
                    runTurn {
                        turnOrchestrator.submitAgentTurnForExistingUserMessage(
                            session = session,
                            isPermanent = state.isActiveSessionPermanent,
                            history = historySnapshot,
                            userText = userText,
                            agentMessageId = nextId("msg"),
                            settings = settings,
                            onStageChanged = { stage ->
                                _uiState.update { it.copy(turnStage = stage) }
                            },
                        )
                    }
                }
            }

            result.onSuccess { agentMessage ->
                pendingResend = null
                handleTurnSuccess(agentMessage, settings)
            }.onFailure { error ->
                handleTurnFailure(error, "Failed to resend message.")
            }
        }
    }

    private suspend fun runTurn(block: suspend () -> Result<ChatMessage>): Result<ChatMessage> =
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            Result.failure(throwable)
        }

    private fun appendUserMessage(userMessage: ChatMessage) {
        _uiState.update { current ->
            if (current.messages.any { it.id == userMessage.id }) {
                current
            } else {
                current.copy(messages = current.messages + userMessage)
            }
        }
    }

    private fun handleTurnSuccess(agentMessage: ChatMessage, settings: ChatSettings) {
        _uiState.update { current ->
            val turnUsage = agentMessage.turnUsage
            val added = listOfNotNull(turnUsage?.stt, turnUsage?.agent, turnUsage?.tts)
                .fold(UsageMetrics()) { acc, m -> acc + m }
            current.copy(
                messages = current.messages + agentMessage,
                sessionUsage = current.sessionUsage + added,
                turnErrorMessage = null,
                canResendLastTurn = false,
            )
        }
        viewModelScope.launch {
            if (settings.autoPlayReplies && !agentMessage.audioPath.isNullOrBlank()) {
                audioPlayer.play(agentMessage.id, agentMessage.audioPath)
            }
        }
    }

    private fun handleTurnFailure(error: Throwable, fallbackMessage: String) {
        val message = error.message ?: fallbackMessage
        // If the user message was created before the failure, remember its text so a
        // resend can skip STT and retry only agent + TTS.
        pendingResend?.let { pending ->
            val existing = _uiState.value.messages.firstOrNull { it.id == pending.userMessageId }
            if (existing != null && pending.userText == null) {
                pendingResend = pending.copy(userText = existing.text)
            }
        }
        _uiState.update { current ->
            current.copy(
                turnStage = ChatTurnStage.IDLE,
                turnErrorMessage = message,
                canResendLastTurn = pendingResend != null,
            )
        }
        toastManager.show(
            message = message,
            duration = ToastDuration.Long,
            type = ToastType.Error,
        )
    }

    private fun clearPendingResend() {
        val pending = pendingResend ?: return
        pendingResend = null
        // Only delete the clip when no user message references it (i.e. STT never
        // succeeded); otherwise ChatMessage.audioPath would dangle.
        if (pending.userText == null) {
            pending.clip?.let { audioStorage.deleteFile(it.filePath) }
        }
    }

    private fun startRecordingTimer() {
        recordingTimerJob?.cancel()
        val startedAt = nowEpochMs()
        recordingTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(100L)
                _uiState.update {
                    if (it.isRecording) {
                        it.copy(recordingElapsedMs = (nowEpochMs() - startedAt).coerceAtLeast(0L))
                    } else {
                        it
                    }
                }
            }
        }
    }

    private fun nextId(prefix: String): String = "$prefix-${nowEpochMs()}-${idCounter++}"

    override fun onCleared() {
        super.onCleared()
        recordingTimerJob?.cancel()
    }
}

/**
 * The last submitted turn, retained after a failure so it can be resent.
 * [userText] is null only while STT has not succeeded yet (voice turn); once the
 * user message exists it holds the transcript/text and resend skips STT.
 */
private data class PendingTurn(
    val userMessageId: String,
    val sessionId: String,
    val clip: RecordedAudioClip?,
    val userText: String?,
)
