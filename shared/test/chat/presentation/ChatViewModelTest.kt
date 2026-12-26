package de.franzsw.ststutor.chat.presentation

import de.franzsw.ststutor.chat.domain.ChatAgentProvider
import de.franzsw.ststutor.chat.domain.ChatAgentResponse
import de.franzsw.ststutor.chat.domain.ChatAudioPlayer
import de.franzsw.ststutor.chat.domain.ChatAudioRecorder
import de.franzsw.ststutor.chat.domain.ChatAudioStorage
import de.franzsw.ststutor.chat.domain.ChatHistoryMessage
import de.franzsw.ststutor.chat.domain.ChatMessage
import de.franzsw.ststutor.chat.domain.ChatMessageRole
import de.franzsw.ststutor.chat.domain.ChatPlaybackState
import de.franzsw.ststutor.chat.domain.ChatPromptBuilder
import de.franzsw.ststutor.chat.domain.ChatSession
import de.franzsw.ststutor.chat.domain.ChatSessionRepository
import de.franzsw.ststutor.chat.domain.ChatSessionVocabulary
import de.franzsw.ststutor.chat.domain.ChatSettings
import de.franzsw.ststutor.chat.domain.ChatSettingsPort
import de.franzsw.ststutor.chat.domain.ChatTurnOrchestrator
import de.franzsw.ststutor.chat.domain.ChatTurnStage
import de.franzsw.ststutor.chat.domain.ChatUsagePort
import de.franzsw.ststutor.chat.domain.ChatVocabularyPort
import de.franzsw.ststutor.chat.domain.RecordedAudioClip
import de.franzsw.ststutor.chat.domain.SpeechToTextProvider
import de.franzsw.ststutor.chat.domain.TextToSpeechProvider
import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.presentation.platform.ToastDuration
import de.franzsw.ststutor.core.presentation.platform.ToastManager
import de.franzsw.ststutor.core.presentation.platform.ToastMessage
import de.franzsw.ststutor.core.presentation.platform.ToastType
import de.franzsw.ststutor.core.presentation.util.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private class FakeSettingsPort(
        initial: ChatSettings = ChatSettings(
            targetLanguage = "hu",
            userLanguage = "de",
            cefrLevelCode = "B1",
            sttProviderId = "openrouter",
            sttModelName = "elevenlabs/scribe-v3",
            sttApiKey = "or-key",
            ttsProviderId = "openrouter",
            ttsModelName = "elevenlabs/eleven-flash-v2.5",
            ttsVoiceId = "polm59PrdXp5lKpce2EG",
            ttsApiKey = "or-key",
            agentProviderId = "grok_voice",
            agentModelName = "grok-4.7",
            agentApiKey = "xai-key",
            autoPlayReplies = true,
            includeVocabulary = true,
            saveSessionPermanently = false,
            additionalSystemPrompt = "",
            isReadyForChat = true,
        ),
    ) : ChatSettingsPort {
        val state = MutableStateFlow(initial)
        override suspend fun getCurrentSettings(): ChatSettings = state.value
        override fun observeSettings(): Flow<ChatSettings> = state
        override suspend fun updateIncludeVocabulary(enabled: Boolean) {
            state.update { it.copy(includeVocabulary = enabled) }
        }
        override suspend fun updateSaveSessionPermanently(enabled: Boolean) {
            state.update { it.copy(saveSessionPermanently = enabled) }
        }
    }

    private class FakeSessionRepository : ChatSessionRepository {
        val sessions = MutableStateFlow<List<ChatSession>>(emptyList())
        val messages = mutableListOf<ChatMessage>()
        override fun observeSessions(): Flow<List<ChatSession>> = sessions
        override fun observeSessionsByTargetLanguage(targetLanguage: String): Flow<List<ChatSession>> =
            sessions.map { list -> list.filter { it.targetLanguage == targetLanguage } }
        override fun observeMessages(sessionId: String): Flow<List<ChatMessage>> =
            MutableStateFlow(messages.filter { it.sessionId == sessionId })
        override suspend fun getSession(sessionId: String): ChatSession? = sessions.value.firstOrNull { it.id == sessionId }
        override suspend fun getSessionIdsByTargetLanguage(targetLanguage: String): List<String> =
            sessions.value.filter { it.targetLanguage == targetLanguage }.map { it.id }
        override suspend fun getMessages(sessionId: String): List<ChatMessage> = messages.filter { it.sessionId == sessionId }
        override suspend fun createSession(session: ChatSession) { sessions.update { listOf(session) + it } }
        override suspend fun updateSessionTitleAndTimestamp(sessionId: String, title: String, updatedAtEpochMs: Long) {
            sessions.update { list -> list.map { if (it.id == sessionId) it.copy(title = title, updatedAtEpochMs = updatedAtEpochMs) else it } }
        }
        override suspend fun updateSessionTimestamp(sessionId: String, updatedAtEpochMs: Long) = Unit
        override suspend fun insertMessage(message: ChatMessage) { messages += message }
        override suspend fun deleteSession(sessionId: String) {
            sessions.update { list -> list.filterNot { it.id == sessionId } }
            messages.removeAll { it.sessionId == sessionId }
        }
        override suspend fun deleteSessionsByTargetLanguage(targetLanguage: String) {
            val removedIds = sessions.value.filter { it.targetLanguage == targetLanguage }.map { it.id }.toSet()
            sessions.update { list -> list.filterNot { it.targetLanguage == targetLanguage } }
            messages.removeAll { it.sessionId in removedIds }
        }
    }

    private class FakeAudioRecorder : ChatAudioRecorder {
        var lastOutputPath: String = ""
        override suspend fun startRecording(outputPath: String): Result<Unit> {
            lastOutputPath = outputPath
            return Result.success(Unit)
        }
        override suspend fun stopRecording(): Result<RecordedAudioClip> =
            Result.success(RecordedAudioClip(lastOutputPath, 1400L, byteArrayOf(1, 2, 3)))
        override suspend fun cancelRecording() = Unit
    }

    private class FakeAudioPlayer : ChatAudioPlayer {
        override val playbackState = MutableStateFlow(ChatPlaybackState())
        val playedMessageIds = mutableListOf<String>()
        var stoppedCount = 0
        override suspend fun togglePlayPause(messageId: String, filePath: String) {
            playedMessageIds += messageId
        }
        override suspend fun play(messageId: String, filePath: String) {
            playedMessageIds += messageId
            playbackState.value = ChatPlaybackState(messageId, isPlaying = true)
        }
        override suspend fun stop() {
            stoppedCount++
            playbackState.value = ChatPlaybackState()
        }
    }

    private class FakeAudioStorage : ChatAudioStorage {
        val deletedPermanentIds = mutableListOf<String>()
        val deletedEphemeralIds = mutableListOf<String>()
        var cleanedUpEphemeral = false
        override fun createUserAudioPath(sessionId: String, messageId: String, permanent: Boolean) = "/audio/$sessionId/$messageId.m4a"
        override fun saveAgentAudio(sessionId: String, messageId: String, mp3Bytes: ByteArray, permanent: Boolean) = "/audio/$sessionId/$messageId.mp3"
        override fun deleteSessionAudio(sessionId: String, permanent: Boolean) {
            if (permanent) deletedPermanentIds += sessionId else deletedEphemeralIds += sessionId
        }
        override fun deleteFile(path: String) = Unit
        override fun cleanupEphemeralAudio() { cleanedUpEphemeral = true }
    }

    private fun createViewModel(
        settingsPort: FakeSettingsPort = FakeSettingsPort(),
        repo: FakeSessionRepository = FakeSessionRepository(),
        player: FakeAudioPlayer = FakeAudioPlayer(),
        storage: FakeAudioStorage = FakeAudioStorage(),
    ): ChatViewModel {
        val orchestrator = ChatTurnOrchestrator(
            sttProvider = object : SpeechToTextProvider {
                override suspend fun transcribe(audioBytes: ByteArray, format: String, language: String, model: String, apiKey: String) =
                    Result.success("Szia!")
            },
            agentProvider = object : ChatAgentProvider {
                override suspend fun generateTurn(providerId: String, systemPrompt: String, history: List<ChatHistoryMessage>, userMessage: String, model: String, apiKey: String, reasoningEffort: ReasoningEffort) =
                    Result.success(ChatAgentResponse(reply = "Szia! Hogy vagy?", corrections = emptyList()))
            },
            ttsProvider = object : TextToSpeechProvider {
                override suspend fun synthesize(text: String, voiceId: String, language: String, model: String, apiKey: String) =
                    Result.success(byteArrayOf(9, 8, 7))
            },
            promptBuilder = ChatPromptBuilder(),
            vocabularyPort = object : ChatVocabularyPort {
                override suspend fun getSessionVocabulary(targetLanguage: String) = ChatSessionVocabulary()
                override suspend fun addUnknownWord(term: String, targetLanguage: String, userLanguage: String, explanation: String) = Unit
                override suspend fun recordPracticeByTerm(term: String, targetLanguage: String, contextNote: String?) = Unit
            },
            sessionRepository = repo,
            audioStorage = storage,
        )
        return ChatViewModel(settingsPort, repo, orchestrator, FakeAudioRecorder(), player, storage) { 1000L }
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun lobbyTogglesAndNewSessionTransitionsToActiveChatAndAutoPlaysReply() = runTest {
        val settingsPort = FakeSettingsPort()
        val player = FakeAudioPlayer()
        val storage = FakeAudioStorage()
        val viewModel = createViewModel(settingsPort = settingsPort, player = player, storage = storage)

        assertTrue(storage.cleanedUpEphemeral)
        assertNull(viewModel.uiState.value.activeSession)

        viewModel.onAction(ChatAction.ToggleIncludeVocabulary(false))
        viewModel.onAction(ChatAction.ToggleSaveSessionPermanently(false))
        assertFalse(viewModel.uiState.value.includeVocabulary)

        viewModel.onAction(ChatAction.StartNewSession)
        val activeSession = viewModel.uiState.value.activeSession
        assertNotNull(activeSession)

        viewModel.onAction(ChatAction.OpenKeyboardInput)
        assertTrue(viewModel.uiState.value.isKeyboardInputVisible)
        viewModel.onAction(ChatAction.UpdateTextDraft("Szia!"))
        viewModel.onAction(ChatAction.SendTextMessage)

        assertEquals(2, viewModel.uiState.value.messages.size)
        assertEquals(1, player.playedMessageIds.size)

        val agentId = viewModel.uiState.value.messages.last().id
        viewModel.onAction(ChatAction.ToggleTranscriptExpanded(agentId))
        assertTrue(agentId in viewModel.uiState.value.expandedTranscriptIds)

        viewModel.onAction(ChatAction.ExitActiveSession)
        assertNull(viewModel.uiState.value.activeSession)
        assertEquals(listOf(activeSession.id), storage.deletedEphemeralIds)
    }

    @Test
    fun permanentSessionPersistsAndCanBeDeletedFromLobby() = runTest {
        val settingsPort = FakeSettingsPort(
            FakeSettingsPort().state.value.copy(saveSessionPermanently = true),
        )
        val repo = FakeSessionRepository()
        val storage = FakeAudioStorage()
        val viewModel = createViewModel(settingsPort = settingsPort, repo = repo, storage = storage)

        viewModel.onAction(ChatAction.StartNewSession)
        val sessionId = viewModel.uiState.value.activeSession!!.id
        viewModel.onAction(ChatAction.ExitActiveSession)

        assertEquals(1, viewModel.uiState.value.savedSessions.size)

        viewModel.onAction(ChatAction.RequestDeleteSession(sessionId))
        viewModel.onAction(ChatAction.ConfirmDeleteSession)
        assertTrue(viewModel.uiState.value.savedSessions.isEmpty())
        assertEquals(listOf(sessionId), storage.deletedPermanentIds)
    }

    @Test
    fun headerSessionAndDailyUsageUpdateAfterTurn() = runTest {
        val dailyFlow = MutableStateFlow(de.franzsw.ststutor.core.usage.domain.UsageMetrics(inputTokens = 500L, costUsd = 0.01))
        val usagePort = object : ChatUsagePort {
            override fun observeDailyUsage() = dailyFlow
            override suspend fun computeAndRecord(
                category: de.franzsw.ststutor.core.usage.domain.UsageCategory,
                providerId: String,
                modelName: String,
                metrics: de.franzsw.ststutor.core.usage.domain.UsageMetrics,
                reportedCostUsd: Double?,
            ): de.franzsw.ststutor.core.usage.domain.UsageMetrics =
                metrics.copy(costUsd = reportedCostUsd ?: 0.002)
        }
        val settingsPort = FakeSettingsPort()
        val repo = FakeSessionRepository()
        val storage = FakeAudioStorage()
        val orchestrator = ChatTurnOrchestrator(
            sttProvider = object : SpeechToTextProvider {
                override suspend fun transcribe(audioBytes: ByteArray, format: String, language: String, model: String, apiKey: String) =
                    Result.success("Szia")
            },
            agentProvider = object : ChatAgentProvider {
                override suspend fun generateTurn(
                    providerId: String,
                    systemPrompt: String,
                    history: List<ChatHistoryMessage>,
                    userMessage: String,
                    model: String,
                    apiKey: String,
                    reasoningEffort: ReasoningEffort,
                ) = Result.success(
                    ChatAgentResponse(
                        reply = "Szia!",
                        inputTokens = 100L,
                        outputTokens = 25L,
                        reportedCostUsd = 0.001,
                    ),
                )
            },
            ttsProvider = object : TextToSpeechProvider {
                override suspend fun synthesize(text: String, voiceId: String, language: String, model: String, apiKey: String) =
                    Result.success(byteArrayOf(1, 2))
            },
            promptBuilder = ChatPromptBuilder(),
            vocabularyPort = object : ChatVocabularyPort {
                override suspend fun getSessionVocabulary(targetLanguage: String) = ChatSessionVocabulary()
                override suspend fun addUnknownWord(term: String, targetLanguage: String, userLanguage: String, explanation: String) = Unit
                override suspend fun recordPracticeByTerm(term: String, targetLanguage: String, contextNote: String?) = Unit
            },
            sessionRepository = repo,
            audioStorage = storage,
            usagePort = usagePort,
        )
        val viewModel = ChatViewModel(
            settingsPort = settingsPort,
            sessionRepository = repo,
            turnOrchestrator = orchestrator,
            audioRecorder = FakeAudioRecorder(),
            audioPlayer = FakeAudioPlayer(),
            audioStorage = storage,
            usagePort = usagePort,
        )

        assertEquals(500L, viewModel.uiState.value.dailyUsage.totalTokens)
        assertEquals(0.01, viewModel.uiState.value.dailyUsage.costUsd, 1e-9)

        viewModel.onAction(ChatAction.StartNewSession)
        viewModel.onAction(ChatAction.UpdateTextDraft("Szia"))
        viewModel.onAction(ChatAction.SendTextMessage)

        assertEquals(125L, viewModel.uiState.value.sessionUsage.totalTokens)
        assertEquals(5L, viewModel.uiState.value.sessionUsage.characters)
        assertEquals(0.003, viewModel.uiState.value.sessionUsage.costUsd, 1e-9)
        val agentMsg = viewModel.uiState.value.messages.last()
        assertEquals(0.003, agentMsg.turnUsage?.totalCostUsd!!, 1e-9)
    }

    @Test
    fun failuresEmitErrorToasts() = runTest {
        val settingsPort = FakeSettingsPort()
        val repo = FakeSessionRepository()
        val storage = FakeAudioStorage()
        val player = FakeAudioPlayer()
        val toastManager = ToastManager()
        val toasts = mutableListOf<ToastMessage>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            toastManager.messages.toList(toasts)
        }
        val failingRecorder = object : ChatAudioRecorder {
            override suspend fun startRecording(outputPath: String) =
                Result.failure<Unit>(IllegalStateException("Mic unavailable"))
            override suspend fun stopRecording() =
                Result.failure<RecordedAudioClip>(IllegalStateException("No clip"))
            override suspend fun cancelRecording() = Unit
        }
        val orchestrator = ChatTurnOrchestrator(
            sttProvider = object : SpeechToTextProvider {
                override suspend fun transcribe(audioBytes: ByteArray, format: String, language: String, model: String, apiKey: String) =
                    Result.success("Szia")
            },
            agentProvider = object : ChatAgentProvider {
                override suspend fun generateTurn(providerId: String, systemPrompt: String, history: List<ChatHistoryMessage>, userMessage: String, model: String, apiKey: String, reasoningEffort: ReasoningEffort) =
                    Result.failure<ChatAgentResponse>(IllegalStateException("Agent unreachable"))
            },
            ttsProvider = object : TextToSpeechProvider {
                override suspend fun synthesize(text: String, voiceId: String, language: String, model: String, apiKey: String) =
                    Result.success(byteArrayOf(1))
            },
            promptBuilder = ChatPromptBuilder(),
            vocabularyPort = object : ChatVocabularyPort {
                override suspend fun getSessionVocabulary(targetLanguage: String) = ChatSessionVocabulary()
                override suspend fun addUnknownWord(term: String, targetLanguage: String, userLanguage: String, explanation: String) = Unit
                override suspend fun recordPracticeByTerm(term: String, targetLanguage: String, contextNote: String?) = Unit
            },
            sessionRepository = repo,
            audioStorage = storage,
        )
        val viewModel = ChatViewModel(
            settingsPort = settingsPort,
            sessionRepository = repo,
            turnOrchestrator = orchestrator,
            audioRecorder = failingRecorder,
            audioPlayer = player,
            audioStorage = storage,
            toastManager = toastManager,
        ) { 1000L }

        viewModel.onAction(ChatAction.StartNewSession)
        viewModel.onAction(ChatAction.StartRecording)
        assertEquals(UiText.DynamicString("Mic unavailable"), toasts.lastOrNull()?.text)
        assertEquals(ToastType.Error, toasts.lastOrNull()?.type)
        assertEquals(ToastDuration.Long, toasts.lastOrNull()?.duration)

        viewModel.onAction(ChatAction.UpdateTextDraft("Szia"))
        viewModel.onAction(ChatAction.SendTextMessage)
        assertEquals(UiText.DynamicString("Agent unreachable"), toasts.lastOrNull()?.text)
        assertEquals(ToastType.Error, toasts.lastOrNull()?.type)
        assertEquals(ToastDuration.Long, toasts.lastOrNull()?.duration)

        collectJob.cancel()
    }

    @Test
    fun textFailureThenResendSucceedsWithoutDuplicateUserMessage() = runTest {
        val settingsPort = FakeSettingsPort()
        val repo = FakeSessionRepository()
        val storage = FakeAudioStorage()
        var agentCalls = 0
        val orchestrator = ChatTurnOrchestrator(
            sttProvider = object : SpeechToTextProvider {
                override suspend fun transcribe(audioBytes: ByteArray, format: String, language: String, model: String, apiKey: String) =
                    Result.success("Szia!")
            },
            agentProvider = object : ChatAgentProvider {
                override suspend fun generateTurn(
                    providerId: String,
                    systemPrompt: String,
                    history: List<ChatHistoryMessage>,
                    userMessage: String,
                    model: String,
                    apiKey: String,
                    reasoningEffort: ReasoningEffort,
                ): Result<ChatAgentResponse> {
                    agentCalls++
                    return if (agentCalls == 1) {
                        Result.failure(IllegalStateException("Agent unreachable"))
                    } else {
                        Result.success(ChatAgentResponse(reply = "Szia! Hogy vagy?", corrections = emptyList()))
                    }
                }
            },
            ttsProvider = object : TextToSpeechProvider {
                override suspend fun synthesize(text: String, voiceId: String, language: String, model: String, apiKey: String) =
                    Result.success(byteArrayOf(9, 8, 7))
            },
            promptBuilder = ChatPromptBuilder(),
            vocabularyPort = object : ChatVocabularyPort {
                override suspend fun getSessionVocabulary(targetLanguage: String) = ChatSessionVocabulary()
                override suspend fun addUnknownWord(term: String, targetLanguage: String, userLanguage: String, explanation: String) = Unit
                override suspend fun recordPracticeByTerm(term: String, targetLanguage: String, contextNote: String?) = Unit
            },
            sessionRepository = repo,
            audioStorage = storage,
        )
        val viewModel = ChatViewModel(
            settingsPort = settingsPort,
            sessionRepository = repo,
            turnOrchestrator = orchestrator,
            audioRecorder = FakeAudioRecorder(),
            audioPlayer = FakeAudioPlayer(),
            audioStorage = storage,
        ) { 1000L }

        viewModel.onAction(ChatAction.StartNewSession)
        viewModel.onAction(ChatAction.UpdateTextDraft("Szia"))
        viewModel.onAction(ChatAction.SendTextMessage)

        assertEquals(1, viewModel.uiState.value.messages.size)
        assertEquals(ChatMessageRole.USER, viewModel.uiState.value.messages.single().role)
        assertEquals(ChatTurnStage.IDLE, viewModel.uiState.value.turnStage)
        assertEquals("Agent unreachable", viewModel.uiState.value.turnErrorMessage)
        assertTrue(viewModel.uiState.value.canResendLastTurn)

        viewModel.onAction(ChatAction.ResendLastTurn)

        assertEquals(2, viewModel.uiState.value.messages.size)
        assertEquals(1, viewModel.uiState.value.messages.count { it.role == ChatMessageRole.USER })
        assertEquals(2, agentCalls)
        assertNull(viewModel.uiState.value.turnErrorMessage)
        assertFalse(viewModel.uiState.value.canResendLastTurn)
    }

    @Test
    fun voiceSttFailureThenResendReusesClip() = runTest {
        val settingsPort = FakeSettingsPort()
        val repo = FakeSessionRepository()
        val storage = FakeAudioStorage()
        var sttCalls = 0
        var agentCalls = 0
        val orchestrator = ChatTurnOrchestrator(
            sttProvider = object : SpeechToTextProvider {
                override suspend fun transcribe(
                    audioBytes: ByteArray,
                    format: String,
                    language: String,
                    model: String,
                    apiKey: String,
                ): Result<String> {
                    sttCalls++
                    return if (sttCalls == 1) {
                        Result.failure(IllegalStateException("STT unreachable"))
                    } else {
                        Result.success("Szia!")
                    }
                }
            },
            agentProvider = object : ChatAgentProvider {
                override suspend fun generateTurn(
                    providerId: String,
                    systemPrompt: String,
                    history: List<ChatHistoryMessage>,
                    userMessage: String,
                    model: String,
                    apiKey: String,
                    reasoningEffort: ReasoningEffort,
                ): Result<ChatAgentResponse> {
                    agentCalls++
                    return Result.success(ChatAgentResponse(reply = "Szia! Hogy vagy?", corrections = emptyList()))
                }
            },
            ttsProvider = object : TextToSpeechProvider {
                override suspend fun synthesize(text: String, voiceId: String, language: String, model: String, apiKey: String) =
                    Result.success(byteArrayOf(9, 8, 7))
            },
            promptBuilder = ChatPromptBuilder(),
            vocabularyPort = object : ChatVocabularyPort {
                override suspend fun getSessionVocabulary(targetLanguage: String) = ChatSessionVocabulary()
                override suspend fun addUnknownWord(term: String, targetLanguage: String, userLanguage: String, explanation: String) = Unit
                override suspend fun recordPracticeByTerm(term: String, targetLanguage: String, contextNote: String?) = Unit
            },
            sessionRepository = repo,
            audioStorage = storage,
        )
        val viewModel = ChatViewModel(
            settingsPort = settingsPort,
            sessionRepository = repo,
            turnOrchestrator = orchestrator,
            audioRecorder = FakeAudioRecorder(),
            audioPlayer = FakeAudioPlayer(),
            audioStorage = storage,
        ) { 1000L }

        viewModel.onAction(ChatAction.StartNewSession)
        viewModel.onAction(ChatAction.StartRecording)
        viewModel.onAction(ChatAction.StopAndSendRecording)

        assertTrue(viewModel.uiState.value.messages.isEmpty())
        assertEquals(1, sttCalls)
        assertEquals(0, agentCalls)
        assertTrue(viewModel.uiState.value.canResendLastTurn)
        assertNotNull(viewModel.uiState.value.turnErrorMessage)

        viewModel.onAction(ChatAction.ResendLastTurn)

        assertEquals(2, sttCalls)
        assertEquals(1, agentCalls)
        assertEquals(2, viewModel.uiState.value.messages.size)
        assertNull(viewModel.uiState.value.turnErrorMessage)
        assertFalse(viewModel.uiState.value.canResendLastTurn)
    }

    @Test
    fun voiceAgentFailureResendDoesNotRecallStt() = runTest {
        val settingsPort = FakeSettingsPort()
        val repo = FakeSessionRepository()
        val storage = FakeAudioStorage()
        var sttCalls = 0
        var agentCalls = 0
        val orchestrator = ChatTurnOrchestrator(
            sttProvider = object : SpeechToTextProvider {
                override suspend fun transcribe(
                    audioBytes: ByteArray,
                    format: String,
                    language: String,
                    model: String,
                    apiKey: String,
                ): Result<String> {
                    sttCalls++
                    return Result.success("Szia!")
                }
            },
            agentProvider = object : ChatAgentProvider {
                override suspend fun generateTurn(
                    providerId: String,
                    systemPrompt: String,
                    history: List<ChatHistoryMessage>,
                    userMessage: String,
                    model: String,
                    apiKey: String,
                    reasoningEffort: ReasoningEffort,
                ): Result<ChatAgentResponse> {
                    agentCalls++
                    return if (agentCalls == 1) {
                        Result.failure(IllegalStateException("Agent unreachable"))
                    } else {
                        Result.success(ChatAgentResponse(reply = "Szia! Hogy vagy?", corrections = emptyList()))
                    }
                }
            },
            ttsProvider = object : TextToSpeechProvider {
                override suspend fun synthesize(text: String, voiceId: String, language: String, model: String, apiKey: String) =
                    Result.success(byteArrayOf(9, 8, 7))
            },
            promptBuilder = ChatPromptBuilder(),
            vocabularyPort = object : ChatVocabularyPort {
                override suspend fun getSessionVocabulary(targetLanguage: String) = ChatSessionVocabulary()
                override suspend fun addUnknownWord(term: String, targetLanguage: String, userLanguage: String, explanation: String) = Unit
                override suspend fun recordPracticeByTerm(term: String, targetLanguage: String, contextNote: String?) = Unit
            },
            sessionRepository = repo,
            audioStorage = storage,
        )
        val viewModel = ChatViewModel(
            settingsPort = settingsPort,
            sessionRepository = repo,
            turnOrchestrator = orchestrator,
            audioRecorder = FakeAudioRecorder(),
            audioPlayer = FakeAudioPlayer(),
            audioStorage = storage,
        ) { 1000L }

        viewModel.onAction(ChatAction.StartNewSession)
        viewModel.onAction(ChatAction.StartRecording)
        viewModel.onAction(ChatAction.StopAndSendRecording)

        assertEquals(1, viewModel.uiState.value.messages.size)
        assertEquals(1, sttCalls)
        assertTrue(viewModel.uiState.value.canResendLastTurn)

        viewModel.onAction(ChatAction.ResendLastTurn)

        assertEquals(1, sttCalls)
        assertEquals(2, agentCalls)
        assertEquals(2, viewModel.uiState.value.messages.size)
        assertEquals(1, viewModel.uiState.value.messages.count { it.role == ChatMessageRole.USER })
    }
}
