package de.franzsw.ststutor.livetutor.presentation

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.presentation.platform.ToastDuration
import de.franzsw.ststutor.core.presentation.platform.ToastManager
import de.franzsw.ststutor.core.presentation.platform.ToastMessage
import de.franzsw.ststutor.core.presentation.platform.ToastType
import de.franzsw.ststutor.core.presentation.util.UiText
import de.franzsw.ststutor.livetutor.domain.AudioController
import de.franzsw.ststutor.livetutor.domain.AudioFormat
import de.franzsw.ststutor.livetutor.domain.AudioPermissionState
import de.franzsw.ststutor.livetutor.domain.DefaultProviderRegistry
import de.franzsw.ststutor.livetutor.domain.SessionSummarizer
import de.franzsw.ststutor.livetutor.domain.SessionSummary
import de.franzsw.ststutor.livetutor.domain.SessionSummaryContent
import de.franzsw.ststutor.livetutor.domain.SessionSummaryRepository
import de.franzsw.ststutor.livetutor.domain.ToolCallRequest
import de.franzsw.ststutor.livetutor.domain.TranscriptRole
import de.franzsw.ststutor.livetutor.domain.TranscriptTurn
import de.franzsw.ststutor.livetutor.domain.TutorConnectionState
import de.franzsw.ststutor.livetutor.domain.TutorPracticeOutcome
import de.franzsw.ststutor.livetutor.domain.TutorPromptBuilder
import de.franzsw.ststutor.livetutor.domain.TutorSessionController
import de.franzsw.ststutor.livetutor.domain.TutorSessionSettings
import de.franzsw.ststutor.livetutor.domain.TutorSessionVocabulary
import de.franzsw.ststutor.livetutor.domain.TutorSettingsPort
import de.franzsw.ststutor.livetutor.domain.TutorToolExecutor
import de.franzsw.ststutor.livetutor.domain.TutorTools
import de.franzsw.ststutor.livetutor.domain.TutorUsagePort
import de.franzsw.ststutor.livetutor.domain.TutorVocabularyEntry
import de.franzsw.ststutor.livetutor.domain.TutorVocabularyPort
import de.franzsw.ststutor.livetutor.domain.VoiceSessionEvent
import de.franzsw.ststutor.livetutor.fakes.FakeSpeechToSpeechProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class LiveTutorViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun settingsReadinessAndHeaderMetadataUpdateReactively() = runTest {
        val settingsFlow = MutableStateFlow(defaultSettings(apiKey = null))
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val viewModel = createViewModel(settingsFlow, provider, audio)

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isConfigured)
        assertEquals("es", viewModel.uiState.value.targetLanguage)
        assertEquals("B2", viewModel.uiState.value.cefrLevelCode)

        settingsFlow.value = defaultSettings(
            targetLanguage = "fr",
            cefrLevelCode = "C1",
            apiKey = "secret-key",
        )
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isConfigured)
        assertEquals("fr", viewModel.uiState.value.targetLanguage)
        assertEquals("C1", viewModel.uiState.value.cefrLevelCode)

        collectorJob.cancel()
    }

    @Test
    fun voiceVisualStateTracksTurnTakingMuteInterruptAndError() = runTest {
        val settingsFlow = MutableStateFlow(defaultSettings())
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val viewModel = createViewModel(settingsFlow, provider, audio)

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertEquals(VoiceVisualState.Idle, viewModel.uiState.value.voiceVisualState)

        viewModel.onAction(LiveTutorAction.StartSession)
        advanceUntilIdle()

        val session = provider.createdSessions.single()
        assertEquals(TutorConnectionState.CONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(VoiceVisualState.Listening, viewModel.uiState.value.voiceVisualState)

        session.simulateUserSpeechStarted()
        advanceUntilIdle()
        assertEquals(VoiceVisualState.UserSpeaking, viewModel.uiState.value.voiceVisualState)

        session.simulateUserSpeechStopped()
        advanceUntilIdle()
        assertEquals(VoiceVisualState.Listening, viewModel.uiState.value.voiceVisualState)

        session.simulateAssistantAudio(byteArrayOf(1, 2, 3))
        advanceUntilIdle()
        assertEquals(VoiceVisualState.TutorSpeaking, viewModel.uiState.value.voiceVisualState)

        viewModel.onAction(LiveTutorAction.InterruptAssistant)
        advanceUntilIdle()
        assertEquals(2, audio.flushCount)
        assertEquals(1, session.interruptCount)
        assertEquals(VoiceVisualState.Listening, viewModel.uiState.value.voiceVisualState)

        viewModel.onAction(LiveTutorAction.ToggleMute)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isMuted)

        session.simulateError("Network failed", isRecoverable = false)
        advanceUntilIdle()
        assertEquals(VoiceVisualState.Error, viewModel.uiState.value.voiceVisualState)
        assertEquals("Network failed", viewModel.uiState.value.errorMessage)

        collectorJob.cancel()
    }

    @Test
    fun minorIssuesDisplayNewestFirstAndSupportIndividualDismissal() = runTest {
        val settingsFlow = MutableStateFlow(defaultSettings())
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        var nextId = 0
        val viewModel = createViewModel(
            settingsFlow = settingsFlow,
            provider = provider,
            audio = audio,
            idGenerator = { "issue-${++nextId}" },
        )

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onAction(LiveTutorAction.StartSession)
        advanceUntilIdle()
        val session = provider.createdSessions.single()

        session.simulateToolCall(
            ToolCallRequest(
                callId = "c1",
                name = TutorTools.REPORT_MINOR_ISSUE,
                argumentsJson = """{"userUtterance":"la problema","correctedUtterance":"el problema","explanationInUserLanguage":"Masculine noun","category":"gender"}""",
            ),
        )
        advanceUntilIdle()

        session.simulateToolCall(
            ToolCallRequest(
                callId = "c2",
                name = TutorTools.REPORT_MINOR_ISSUE,
                argumentsJson = """{"userUtterance":"yo sabo","correctedUtterance":"yo sé","explanationInUserLanguage":"Irregular verb","category":"conjugation"}""",
            ),
        )
        advanceUntilIdle()

        val issues = viewModel.uiState.value.visibleMinorIssues
        assertEquals(2, issues.size)
        assertEquals("yo sabo", issues[0].userUtterance)
        assertEquals("la problema", issues[1].userUtterance)

        viewModel.onAction(LiveTutorAction.DismissMinorIssue(issues[0].id))
        advanceUntilIdle()

        val remaining = viewModel.uiState.value.visibleMinorIssues
        assertEquals(1, remaining.size)
        assertEquals("la problema", remaining[0].userUtterance)

        collectorJob.cancel()
    }

    @Test
    fun vocabularyNotificationEmitsToast() = runTest {
        val settingsFlow = MutableStateFlow(defaultSettings())
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val toastManager = ToastManager()
        val toasts = mutableListOf<ToastMessage>()
        val toastJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            toastManager.messages.toList(toasts)
        }
        var nextId = 0
        val viewModel = createViewModel(
            settingsFlow = settingsFlow,
            provider = provider,
            audio = audio,
            toastManager = toastManager,
            idGenerator = { "notif-${++nextId}" },
        )

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect() }
        runCurrent()

        viewModel.onAction(LiveTutorAction.StartSession)
        runCurrent()
        val session = provider.createdSessions.single()

        session.simulateToolCall(
            ToolCallRequest(
                callId = "c1",
                name = TutorTools.SAVE_UNKNOWN_VOCABULARY,
                argumentsJson = """{"term":"madrugar","explanation":"to wake up early"}""",
            ),
        )
        runCurrent()

        assertEquals(1, toasts.size)
        assertEquals(UiText.DynamicString("Saved word: madrugar"), toasts[0].text)
        assertEquals(ToastType.Info, toasts[0].type)

        toastJob.cancel()
        collectorJob.cancel()
    }

    @Test
    fun includeVocabularyInSessionReflectsSettingsAndPersistsThroughPort() = runTest {
        val settingsFlow = MutableStateFlow(defaultSettings())
        val persistedValues = mutableListOf<Boolean>()
        val viewModel = createViewModel(
            settingsFlow = settingsFlow,
            provider = FakeSpeechToSpeechProvider(id = "grok_voice"),
            audio = FakeAudioController(),
            onIncludeVocabularyUpdate = { persistedValues += it },
        )

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.includeVocabularyInSession)

        settingsFlow.value = settingsFlow.value.copy(includeVocabularyInSession = false)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.includeVocabularyInSession)

        viewModel.onAction(LiveTutorAction.SetIncludeVocabularyInSession(true))
        advanceUntilIdle()

        assertEquals(listOf(true), persistedValues)
        assertTrue(viewModel.uiState.value.includeVocabularyInSession)

        collectorJob.cancel()
    }

    @Test
    fun lifecycleCallbacksStopActiveSessionAndPermissionResultHandlesDenials() = runTest {
        val settingsFlow = MutableStateFlow(defaultSettings())
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val toastManager = ToastManager()
        val toasts = mutableListOf<ToastMessage>()
        val toastJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            toastManager.messages.toList(toasts)
        }
        val viewModel = createViewModel(settingsFlow, provider, audio, toastManager = toastManager)

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onAction(LiveTutorAction.AudioPermissionResult(AudioPermissionState.Denied))
        advanceUntilIdle()
        assertEquals(ToastType.Error, toasts.lastOrNull()?.type)
        assertEquals(ToastDuration.Long, toasts.lastOrNull()?.duration)
        assertTrue((toasts.lastOrNull()?.text as? UiText.DynamicString)?.value.orEmpty().contains("Microphone permission"))
        assertFalse(viewModel.uiState.value.isPermissionPermanentlyDenied)
        assertEquals(0, provider.createdSessions.size)

        viewModel.onAction(LiveTutorAction.AudioPermissionResult(AudioPermissionState.PermanentlyDenied))
        advanceUntilIdle()
        assertEquals(ToastType.Error, toasts.lastOrNull()?.type)
        assertEquals(ToastDuration.Long, toasts.lastOrNull()?.duration)
        assertTrue((toasts.lastOrNull()?.text as? UiText.DynamicString)?.value.orEmpty().contains("permanently denied"))
        assertTrue(viewModel.uiState.value.isPermissionPermanentlyDenied)

        viewModel.onAction(LiveTutorAction.AudioPermissionResult(AudioPermissionState.Granted))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isPermissionPermanentlyDenied)
        assertEquals(TutorConnectionState.CONNECTED, viewModel.uiState.value.connectionState)

        toastJob.cancel()

        viewModel.onScreenDisposed()
        advanceUntilIdle()
        assertEquals(TutorConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(1, audio.stopCount)

        // Reconnect and verify onAppStopped() also stops the session
        viewModel.onAction(LiveTutorAction.StartSession)
        advanceUntilIdle()
        assertEquals(TutorConnectionState.CONNECTED, viewModel.uiState.value.connectionState)

        viewModel.onAppStopped()
        advanceUntilIdle()
        assertEquals(TutorConnectionState.DISCONNECTED, viewModel.uiState.value.connectionState)
        assertEquals(2, audio.stopCount)

        collectorJob.cancel()
    }

    @Test
    fun dailyUsageTracksSelectedModelReactively() = runTest {
        val settingsFlow = MutableStateFlow(defaultSettings(modelName = "grok-voice-3.0"))
        val usageByModel = MutableStateFlow(
            mapOf(
                "grok-voice-3.0" to 75L,
                "grok-voice-latest" to 180L,
            ),
        )
        val usagePort = object : TutorUsagePort {
            override fun observeDailyUsageSeconds(modelName: String): Flow<Long> =
                usageByModel.map { it[modelName] ?: 0L }

            override suspend fun addUsage(modelName: String, seconds: Long) = Unit
        }
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val viewModel = createViewModel(
            settingsFlow = settingsFlow,
            provider = provider,
            audio = audio,
            usagePort = usagePort,
        )

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertEquals("grok-voice-3.0", viewModel.uiState.value.modelName)
        assertEquals(75L, viewModel.uiState.value.dailyUsageSeconds)

        settingsFlow.value = defaultSettings(modelName = "grok-voice-latest")
        advanceUntilIdle()

        assertEquals("grok-voice-latest", viewModel.uiState.value.modelName)
        assertEquals(180L, viewModel.uiState.value.dailyUsageSeconds)

        collectorJob.cancel()
    }

    @Test
    fun useAdditionalSystemPromptTogglesAndPersistsThroughPort() = runTest {
        val settingsFlow = MutableStateFlow(defaultSettings())
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val viewModel = createViewModel(settingsFlow, provider, audio)

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.useAdditionalSystemPrompt)

        viewModel.onAction(LiveTutorAction.SetUseAdditionalSystemPrompt(false))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.useAdditionalSystemPrompt)
        assertFalse(settingsFlow.value.useAdditionalSystemPrompt)

        collectorJob.cancel()
    }

    @Test
    fun summarizeSessionHandlesLoadingErrorRetryAndSuccessSave() = runTest {
        val settingsFlow = MutableStateFlow(defaultSettings().copy(summarizationModelName = "grok-4.7"))
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val summaryRepo = FakeSessionSummaryRepository()
        var pendingResponse: CompletableDeferred<Result<SessionSummaryContent>>? = null
        val summarizer = object : SessionSummarizer {
            override suspend fun summarize(
                transcript: List<TranscriptTurn>,
                targetLanguage: String,
                providerId: String,
                modelName: String,
                apiKey: String,
                summarizationSystemPrompt: String,
                reasoningEffort: ReasoningEffort,
            ): Result<SessionSummaryContent> = pendingResponse!!.await()
        }
        val viewModel = createViewModel(
            settingsFlow = settingsFlow,
            provider = provider,
            audio = audio,
            summaryRepository = summaryRepo,
            sessionSummarizer = summarizer,
        )

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onAction(LiveTutorAction.StartSession)
        advanceUntilIdle()
        val session = provider.createdSessions.single()
        session.emitEvent(VoiceSessionEvent.TranscriptReceived(TranscriptRole.USER, "Hola"))
        session.emitEvent(VoiceSessionEvent.TranscriptReceived(TranscriptRole.ASSISTANT, "¡Hola!"))
        advanceUntilIdle()

        viewModel.onAction(LiveTutorAction.EndSession)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showSummarizeSession)
        assertFalse(viewModel.uiState.value.isSummarizing)

        // First attempt fails
        pendingResponse = CompletableDeferred()
        viewModel.onAction(LiveTutorAction.SummarizeSession)
        runCurrent()
        assertTrue(viewModel.uiState.value.isSummarizing)
        assertNull(viewModel.uiState.value.summarizationError)

        pendingResponse.complete(Result.failure(IllegalStateException("Network timeout")))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isSummarizing)
        assertEquals("Network timeout", viewModel.uiState.value.summarizationError)
        assertTrue(viewModel.uiState.value.showSummarizeSession)
        assertTrue(summaryRepo.items.value.isEmpty())

        // Retry succeeds
        pendingResponse = CompletableDeferred()
        viewModel.onAction(LiveTutorAction.SummarizeSession)
        runCurrent()
        pendingResponse.complete(Result.success(SessionSummaryContent("Saludo inicial", "Practicamos saludos básicos.")))
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSummarizing)
        assertNull(viewModel.uiState.value.summarizationError)
        assertFalse(viewModel.uiState.value.showSummarizeSession)
        assertEquals(1, summaryRepo.items.value.size)
        assertEquals("Saludo inicial", summaryRepo.items.value.single().topic)

        collectorJob.cancel()
    }

    @Test
    fun savedSummariesFilterByTargetLanguageAndSelectedSummaryFlowsIntoStartSession() = runTest {
        val settingsFlow = MutableStateFlow(defaultSettings(targetLanguage = "es"))
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val summaryRepo = FakeSessionSummaryRepository(
            listOf(
                SessionSummary("s1", "es", "Tapas", "Ordered tapas in Madrid.", 2_000L),
                SessionSummary("s2", "hu", "Kávézó", "Ordered coffee in Budapest.", 3_000L),
            ),
        )
        val viewModel = createViewModel(
            settingsFlow = settingsFlow,
            provider = provider,
            audio = audio,
            summaryRepository = summaryRepo,
        )

        val collectorJob = backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertEquals(listOf("s1"), viewModel.uiState.value.savedSummaries.map { it.id })

        viewModel.onAction(LiveTutorAction.OpenPreviousSessionSheet)
        assertTrue(viewModel.uiState.value.isPreviousSessionSheetVisible)

        viewModel.onAction(LiveTutorAction.SelectPreviousSummary(summaryRepo.items.value.first()))
        assertFalse(viewModel.uiState.value.isPreviousSessionSheetVisible)
        assertEquals("s1", viewModel.uiState.value.selectedPreviousSummary?.id)

        viewModel.onAction(LiveTutorAction.StartSession)
        advanceUntilIdle()
        val instructions = provider.createdConfigs.single().systemInstructions
        assertTrue(instructions.contains("In the last session, the following was discussed:"))
        assertTrue(instructions.contains("Ordered tapas in Madrid."))

        // Switching target language filters savedSummaries and clears mismatched selection
        settingsFlow.value = defaultSettings(targetLanguage = "hu")
        advanceUntilIdle()
        assertEquals(listOf("s2"), viewModel.uiState.value.savedSummaries.map { it.id })
        assertNull(viewModel.uiState.value.selectedPreviousSummary)

        collectorJob.cancel()
    }

    @Test
    fun liveSessionUsageAndSummaryUsageUpdateUiState() = runTest {
        val settingsFlow = MutableStateFlow(
            defaultSettings(summarizationReasoningEffort = ReasoningEffort.MINIMAL),
        )
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        var summarizerEffort: ReasoningEffort? = null
        val summarizer = object : SessionSummarizer {
            override suspend fun summarize(
                transcript: List<TranscriptTurn>,
                targetLanguage: String,
                providerId: String,
                modelName: String,
                apiKey: String,
                summarizationSystemPrompt: String,
                reasoningEffort: ReasoningEffort,
            ): Result<SessionSummaryContent> {
                summarizerEffort = reasoningEffort
                return Result.success(
                    SessionSummaryContent(
                        topic = "Coffee",
                        summary = "Ordered coffee.",
                        usage = de.franzsw.ststutor.core.usage.domain.UsageMetrics(
                            inputTokens = 1000L,
                            outputTokens = 240L,
                            costUsd = 0.0021,
                        ),
                    ),
                )
            }
        }
        val summaryRepository = FakeSessionSummaryRepository()
        val viewModel = createViewModel(
            settingsFlow = settingsFlow,
            provider = provider,
            audio = audio,
            summaryRepository = summaryRepository,
            sessionSummarizer = summarizer,
        )
        val collectorJob = backgroundScope.launch { viewModel.uiState.collect {} }
        advanceUntilIdle()

        viewModel.onAction(LiveTutorAction.StartSession)
        advanceUntilIdle()
        val session = provider.createdSessions.single()
        session.emitEvent(
            VoiceSessionEvent.UsageReported(
                inputTokens = 100L,
                outputTokens = 50L,
                costUsd = 0.003,
            ),
        )
        session.emitEvent(VoiceSessionEvent.TranscriptReceived(TranscriptRole.USER, "Hola"))
        advanceUntilIdle()

        assertEquals(150L, viewModel.uiState.value.liveSessionUsage.totalTokens)
        assertEquals(0.003, viewModel.uiState.value.liveSessionUsage.costUsd, 1e-9)

        viewModel.onAction(LiveTutorAction.EndSession)
        advanceUntilIdle()
        viewModel.onAction(LiveTutorAction.SummarizeSession)
        advanceUntilIdle()

        val summaryUsage = viewModel.uiState.value.lastSummaryUsage!!
        assertEquals(ReasoningEffort.MINIMAL, summarizerEffort)
        assertEquals(1240L, summaryUsage.totalTokens)
        assertEquals(0.0021, summaryUsage.costUsd, 1e-9)

        collectorJob.cancel()
    }

    private fun TestScope.createViewModel(
        settingsFlow: MutableStateFlow<TutorSessionSettings>,
        provider: FakeSpeechToSpeechProvider,
        audio: FakeAudioController,
        usagePort: TutorUsagePort? = null,
        summaryRepository: SessionSummaryRepository? = null,
        sessionSummarizer: SessionSummarizer? = null,
        toastManager: ToastManager = ToastManager(),
        idGenerator: () -> String = { "id-1" },
        onIncludeVocabularyUpdate: ((Boolean) -> Unit)? = null,
    ): LiveTutorViewModel {
        val settingsPort = object : TutorSettingsPort {
            override suspend fun getCurrentSettings(): TutorSessionSettings = settingsFlow.value
            override fun observeSettings(): Flow<TutorSessionSettings> = settingsFlow
            override suspend fun updateIncludeVocabularyInSession(enabled: Boolean) {
                settingsFlow.value = settingsFlow.value.copy(includeVocabularyInSession = enabled)
                onIncludeVocabularyUpdate?.invoke(enabled)
            }
            override suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean) {
                settingsFlow.value = settingsFlow.value.copy(useAdditionalSystemPrompt = enabled)
            }
        }
        val vocabularyPort = FakeTutorVocabularyPort()
        val controller = TutorSessionController(
            settingsPort = settingsPort,
            vocabularyPort = vocabularyPort,
            providerRegistry = DefaultProviderRegistry(listOf(provider)),
            audioController = audio,
            promptBuilder = TutorPromptBuilder(),
            toolExecutor = TutorToolExecutor(
                vocabularyPort = vocabularyPort,
                nowEpochMs = { 10_000L },
                idGenerator = idGenerator,
            ),
            usagePort = usagePort,
            scope = CoroutineScope(
                backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler),
            ),
        )
        return LiveTutorViewModel(
            sessionController = controller,
            settingsPort = settingsPort,
            usagePort = usagePort,
            summaryRepository = summaryRepository,
            sessionSummarizer = sessionSummarizer,
            toastManager = toastManager,
            nowEpochMs = { 50_000L },
            idGenerator = idGenerator,
        )
    }

    private class FakeSessionSummaryRepository(
        initial: List<SessionSummary> = emptyList(),
    ) : SessionSummaryRepository {
        val items = MutableStateFlow(initial)

        override fun observeByTargetLanguage(targetLanguage: String): Flow<List<SessionSummary>> =
            items.map { list ->
                list.filter { it.targetLanguage == targetLanguage }
                    .sortedByDescending { it.createdAtEpochMs }
            }

        override suspend fun save(summary: SessionSummary) {
            items.value = items.value.filterNot { it.id == summary.id } + summary
        }

        override suspend fun deleteById(id: String) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun deleteAllByTargetLanguage(targetLanguage: String) {
            items.value = items.value.filterNot { it.targetLanguage == targetLanguage }
        }
    }

    private fun defaultSettings(
        targetLanguage: String = "es",
        cefrLevelCode: String = "B2",
        modelName: String = "grok-voice-3.0",
        apiKey: String? = "test-api-key",
        summarizationReasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
    ): TutorSessionSettings = TutorSessionSettings(
        targetLanguage = targetLanguage,
        userLanguage = "en",
        cefrLevelCode = cefrLevelCode,
        providerId = "grok_voice",
        modelName = modelName,
        apiKey = apiKey,
        summarizationReasoningEffort = summarizationReasoningEffort,
    )

    private class FakeAudioController : AudioController {
        private val _isMuted = MutableStateFlow(false)
        override val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

        private val _capturedChunks = MutableSharedFlow<ByteArray>(
            extraBufferCapacity = 64,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val capturedChunks: Flow<ByteArray> = _capturedChunks.asSharedFlow()

        var stopCount: Int = 0
            private set
        var flushCount: Int = 0
            private set

        override suspend fun start(format: AudioFormat) = Unit

        override suspend fun stop() {
            stopCount++
        }

        override fun setMuted(muted: Boolean) {
            _isMuted.value = muted
        }

        override fun playAudioChunk(pcmBytes: ByteArray) = Unit

        override fun flushPlayback() {
            flushCount++
        }
    }

    private class FakeTutorVocabularyPort : TutorVocabularyPort {
        override suspend fun getSessionVocabulary(targetLanguage: String): TutorSessionVocabulary =
            TutorSessionVocabulary()

        override suspend fun addUnknownWord(
            term: String,
            targetLanguage: String,
            userLanguage: String,
            explanation: String,
        ): TutorVocabularyEntry = TutorVocabularyEntry(
            id = "word-1",
            term = term,
            explanation = explanation,
            practiceCount = 0,
        )

        override suspend fun recordPracticeByTerm(
            term: String,
            targetLanguage: String,
            contextNote: String?,
        ): TutorPracticeOutcome? = null
    }
}
