package de.franzsw.ststutor.chat.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.franzsw.ststutor.chat.domain.ChatAudioPlayer
import de.franzsw.ststutor.chat.domain.ChatAudioRecorder
import de.franzsw.ststutor.chat.domain.ChatAudioStorage
import de.franzsw.ststutor.chat.domain.ChatHistoryMessage
import de.franzsw.ststutor.chat.domain.ChatSettings
import de.franzsw.ststutor.chat.domain.ChatSettingsPort
import de.franzsw.ststutor.chat.domain.ChatSession
import de.franzsw.ststutor.chat.domain.ChatSessionRepository
import de.franzsw.ststutor.chat.domain.ChatTurnOrchestrator
import de.franzsw.ststutor.chat.domain.ChatTurnStage
import de.franzsw.ststutor.chat.domain.ChatUsagePort
import de.franzsw.ststutor.core.presentation.platform.ToastDuration
import de.franzsw.ststutor.core.presentation.platform.ToastManager
import de.franzsw.ststutor.core.presentation.platform.ToastType
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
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
                    sessionUsage = UsageMetrics(),
                )
            }
        }
    }

    private fun openSavedSession(sessionId: String) {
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

            val settings = latestSettings ?: settingsPort.getCurrentSettings()
            val historySnapshot = _uiState.value.messages.map {
                ChatHistoryMessage(role = it.role, text = it.text)
            }
            val isFirstUserMessage = _uiState.value.messages.isEmpty()

            val result = turnOrchestrator.submitVoiceTurn(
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
                    _uiState.update { current ->
                        current.copy(messages = current.messages + userMessage)
                    }
                },
            )

            result.onSuccess { agentMessage ->
                _uiState.update { current ->
                    val turnUsage = agentMessage.turnUsage
                    val added = listOfNotNull(turnUsage?.stt, turnUsage?.agent, turnUsage?.tts)
                        .fold(UsageMetrics()) { acc, m -> acc + m }
                    current.copy(
                        messages = current.messages + agentMessage,
                        sessionUsage = current.sessionUsage + added,
                    )
                }
                if (settings.autoPlayReplies && !agentMessage.audioPath.isNullOrBlank()) {
                    audioPlayer.play(agentMessage.id, agentMessage.audioPath)
                }
            }.onFailure { error ->
                toastManager.show(
                    message = error.message ?: "Voice turn failed.",
                    duration = ToastDuration.Long,
                    type = ToastType.Error,
                )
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

        _uiState.update {
            it.copy(
                textDraft = "",
                isKeyboardInputVisible = false,
            )
        }

        viewModelScope.launch {
            val settings = latestSettings ?: settingsPort.getCurrentSettings()
            val historySnapshot = _uiState.value.messages.map {
                ChatHistoryMessage(role = it.role, text = it.text)
            }
            val isFirstUserMessage = _uiState.value.messages.isEmpty()

            val result = turnOrchestrator.submitTextTurn(
                session = session,
                isPermanent = state.isActiveSessionPermanent,
                isFirstUserMessage = isFirstUserMessage,
                history = historySnapshot,
                userMessageId = nextId("msg"),
                agentMessageId = nextId("msg"),
                userText = draft,
                settings = settings,
                onStageChanged = { stage ->
                    _uiState.update { it.copy(turnStage = stage) }
                },
                onUserMessageCreated = { userMessage ->
                    _uiState.update { current ->
                        current.copy(messages = current.messages + userMessage)
                    }
                },
            )

            result.onSuccess { agentMessage ->
                _uiState.update { current ->
                    val turnUsage = agentMessage.turnUsage
                    val added = listOfNotNull(turnUsage?.stt, turnUsage?.agent, turnUsage?.tts)
                        .fold(UsageMetrics()) { acc, m -> acc + m }
                    current.copy(
                        messages = current.messages + agentMessage,
                        sessionUsage = current.sessionUsage + added,
                    )
                }
                if (settings.autoPlayReplies && !agentMessage.audioPath.isNullOrBlank()) {
                    audioPlayer.play(agentMessage.id, agentMessage.audioPath)
                }
            }.onFailure { error ->
                toastManager.show(
                    message = error.message ?: "Failed to send message.",
                    duration = ToastDuration.Long,
                    type = ToastType.Error,
                )
            }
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
