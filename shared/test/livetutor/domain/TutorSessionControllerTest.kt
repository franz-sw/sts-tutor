package de.franzsw.ststutor.livetutor.domain

import de.franzsw.ststutor.livetutor.fakes.FakeSpeechToSpeechProvider
import de.franzsw.ststutor.settings.domain.AppSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class TutorSessionControllerTest {

    @Test
    fun startFailsWhenApiKeyIsMissingWithoutStartingAudioOrProvider() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(apiKey = null),
            provider = provider,
            audioController = audio,
        )

        controller.start()
        advanceUntilIdle()

        val state = controller.uiState.value
        assertEquals(TutorConnectionState.ERROR, state.connectionState)
        assertContains(state.errorMessage.orEmpty(), "Missing API key")
        assertEquals(0, audio.startCount)
        assertEquals(0, provider.createdSessions.size)
    }

    @Test
    fun startFailsWhenProviderIsUnavailableWithoutStartingAudio() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "other_provider")
        val audio = FakeAudioController()
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(providerId = "grok_voice"),
            provider = provider,
            audioController = audio,
        )

        controller.start()
        advanceUntilIdle()

        val state = controller.uiState.value
        assertEquals(TutorConnectionState.ERROR, state.connectionState)
        assertContains(state.errorMessage.orEmpty(), "grok_voice")
        assertEquals(0, audio.startCount)
    }

    @Test
    fun successfulStartupConnectsSessionStartsAudioAndPassesPromptAndTools() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val vocabularyPort = FakeTutorVocabularyPort(
            initialSessionVocabulary = TutorSessionVocabulary(
                activeTargeting = listOf(
                    TutorVocabularyEntry(
                        id = "v1",
                        term = "madrugar",
                        explanation = "to wake up early",
                        practiceCount = 1,
                    ),
                ),
            ),
        )
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = audio,
            vocabularyPort = vocabularyPort,
        )

        controller.start()
        advanceUntilIdle()

        val state = controller.uiState.value
        assertEquals(TutorConnectionState.CONNECTED, state.connectionState)
        assertNull(state.errorMessage)
        assertEquals(1, audio.startCount)
        assertEquals(1, provider.createdSessions.size)

        val session = provider.createdSessions.single()
        assertTrue(session.isConnected)
        assertEquals(3, session.config.tools.size)
        assertEquals("es", session.config.language)
        assertContains(session.config.systemInstructions, "Target language: es")
        assertContains(session.config.systemInstructions, "Target CEFR level: B1")
        assertContains(session.config.systemInstructions, "madrugar (1/3)")
    }

    @Test
    fun vocabularyDisabledSkipsVocabularyFetchAndUsesOnlyMinorIssueTool() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val vocabularyPort = FakeTutorVocabularyPort(
            initialSessionVocabulary = TutorSessionVocabulary(
                activeTargeting = listOf(
                    TutorVocabularyEntry(
                        id = "v1",
                        term = "madrugar",
                        explanation = "to wake up early",
                        practiceCount = 1,
                    ),
                ),
            ),
        )
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(includeVocabularyInSession = false),
            provider = provider,
            audioController = FakeAudioController(),
            vocabularyPort = vocabularyPort,
        )

        controller.start()
        advanceUntilIdle()

        assertEquals(0, vocabularyPort.sessionVocabularyRequests)
        val session = provider.createdSessions.single()
        assertEquals(listOf(TutorTools.reportMinorIssueDefinition), session.config.tools)
        assertContains(session.config.systemInstructions, "## Conversation Rules")
        assertFalse(session.config.systemInstructions.contains("## Vocabulary Reinforcement"))
        assertFalse(session.config.systemInstructions.contains("save_unknown_vocabulary"))
        assertFalse(session.config.systemInstructions.contains("log_vocabulary_practice"))
        assertFalse(session.config.systemInstructions.contains("madrugar"))
    }

    @Test
    fun fullDuplexAudioAndBargeInRoutesAudioAndFlushesPlayback() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = audio,
        )

        controller.start()
        advanceUntilIdle()
        val session = provider.createdSessions.single()

        val micChunk = byteArrayOf(1, 2, 3, 4)
        audio.emitCapturedChunk(micChunk)
        advanceUntilIdle()
        assertEquals(1, session.sentAudioChunks.size)
        assertTrue(session.sentAudioChunks.single().contentEquals(micChunk))

        val assistantChunk = byteArrayOf(9, 8, 7)
        session.simulateAssistantAudio(assistantChunk)
        advanceUntilIdle()
        assertTrue(controller.uiState.value.isAssistantSpeaking)
        assertEquals(1, audio.playedChunks.size)
        assertTrue(audio.playedChunks.single().contentEquals(assistantChunk))

        session.simulateUserSpeechStarted()
        advanceUntilIdle()
        assertEquals(1, audio.flushCount)
        assertTrue(controller.uiState.value.isUserSpeaking)
        assertFalse(controller.uiState.value.isAssistantSpeaking)

        session.simulateUserSpeechStopped()
        advanceUntilIdle()
        assertFalse(controller.uiState.value.isUserSpeaking)
    }

    @Test
    fun muteTogglingBlocksMicForwardingAndUpdatesUiState() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = audio,
        )

        controller.start()
        advanceUntilIdle()
        val session = provider.createdSessions.single()

        controller.toggleMute()
        assertTrue(controller.uiState.value.isMuted)
        assertTrue(audio.isMuted.value)

        audio.emitCapturedChunk(byteArrayOf(1, 2))
        advanceUntilIdle()
        assertEquals(0, session.sentAudioChunks.size)

        controller.toggleMute()
        assertFalse(controller.uiState.value.isMuted)
        assertFalse(audio.isMuted.value)

        audio.emitCapturedChunk(byteArrayOf(3, 4))
        advanceUntilIdle()
        assertEquals(1, session.sentAudioChunks.size)
    }

    @Test
    fun allThreeToolCallsUpdateStateAndSubmitResultsEndToEnd() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val vocabularyPort = FakeTutorVocabularyPort()
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = audio,
            vocabularyPort = vocabularyPort,
        )

        controller.start()
        advanceUntilIdle()
        val session = provider.createdSessions.single()

        session.simulateToolCall(
            ToolCallRequest(
                callId = "c1",
                name = TutorTools.SAVE_UNKNOWN_VOCABULARY,
                argumentsJson = """{"term":"madrugar","explanation":"to wake up early","context":"Necesito madrugar."}""",
            ),
        )
        advanceUntilIdle()

        session.simulateToolCall(
            ToolCallRequest(
                callId = "c2",
                name = TutorTools.LOG_VOCABULARY_PRACTICE,
                argumentsJson = """{"term":"madrugar","contextNote":"Used naturally"}""",
            ),
        )
        advanceUntilIdle()

        session.simulateToolCall(
            ToolCallRequest(
                callId = "c3",
                name = TutorTools.REPORT_MINOR_ISSUE,
                argumentsJson = """{"userUtterance":"la problema","correctedUtterance":"el problema","explanationInUserLanguage":"Masculine noun","category":"gender"}""",
            ),
        )
        advanceUntilIdle()

        assertEquals(3, session.submittedToolResults.size)
        assertFalse(session.submittedToolResults[0].isError)
        assertFalse(session.submittedToolResults[1].isError)
        assertEquals("""{"status":"ok"}""", session.submittedToolResults[2].outputJson)

        val state = controller.uiState.value
        assertEquals(1, state.minorIssues.size)
        assertEquals("la problema", state.minorIssues.single().userUtterance)
        assertEquals(2, state.vocabularyNotifications.size)
        assertEquals("Saved word: madrugar", state.vocabularyNotifications[0].message)
        assertEquals("Practiced: madrugar (1/3)", state.vocabularyNotifications[1].message)
    }

    @Test
    fun stopAndNonRecoverableErrorPerformCleanTeardownAndNewStartClearsPriorFeedback() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = audio,
        )

        controller.start()
        advanceUntilIdle()
        val firstSession = provider.createdSessions.single()

        firstSession.simulateToolCall(
            ToolCallRequest(
                callId = "c-issue",
                name = TutorTools.REPORT_MINOR_ISSUE,
                argumentsJson = """{"userUtterance":"yo sabo","correctedUtterance":"yo sé","explanationInUserLanguage":"Irregular verb","category":"conjugation"}""",
            ),
        )
        advanceUntilIdle()
        assertEquals(1, controller.uiState.value.minorIssues.size)

        firstSession.simulateError("Authentication failed", isRecoverable = false)
        advanceUntilIdle()

        assertEquals(TutorConnectionState.DISCONNECTED, controller.uiState.value.connectionState)
        assertEquals("Authentication failed", controller.uiState.value.errorMessage)
        assertEquals(1, firstSession.disconnectCount)
        assertEquals(1, audio.stopCount)

        // Starting a new session clears prior feedback and error message
        controller.start()
        advanceUntilIdle()

        val secondSession = provider.createdSessions[1]
        assertEquals(TutorConnectionState.CONNECTED, controller.uiState.value.connectionState)
        assertNull(controller.uiState.value.errorMessage)
        assertTrue(controller.uiState.value.minorIssues.isEmpty())
        assertTrue(controller.uiState.value.vocabularyNotifications.isEmpty())

        controller.stop()
        advanceUntilIdle()
        assertEquals(TutorConnectionState.DISCONNECTED, controller.uiState.value.connectionState)
        assertEquals(1, secondSession.disconnectCount)
        assertEquals(2, audio.stopCount)
    }

    @Test
    fun savedPromptChangesAffectOnlyTheNextSessionAndCanBeCleared() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val baseSettings = defaultSettings()
        val defaultPrompt = AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT
        val savedSettings = MutableStateFlow(baseSettings.copy(additionalSystemPrompt = defaultPrompt))
        val controller = createController(
            testScope = backgroundScope,
            settings = baseSettings,
            provider = provider,
            audioController = FakeAudioController(),
            settingsUpdates = savedSettings,
        )
        val basePrompt = TutorPromptBuilder().build(baseSettings)

        controller.start()
        advanceUntilIdle()
        val firstSession = provider.createdSessions.single()
        assertEquals("$basePrompt\n\n$defaultPrompt", firstSession.config.systemInstructions)

        val customPrompt = "Keep replies short.\nAsk about travel."
        savedSettings.value = baseSettings.copy(additionalSystemPrompt = customPrompt)
        advanceUntilIdle()
        assertEquals(firstSession, provider.createdSessions.single())
        assertEquals("$basePrompt\n\n$defaultPrompt", firstSession.config.systemInstructions)

        controller.stop()
        controller.start()
        advanceUntilIdle()
        assertEquals("$basePrompt\n\n$customPrompt", provider.createdSessions[1].config.systemInstructions)

        controller.stop()
        savedSettings.value = baseSettings.copy(additionalSystemPrompt = "")
        controller.start()
        advanceUntilIdle()
        assertEquals(basePrompt, provider.createdSessions[2].config.systemInstructions)
        assertEquals(TutorConnectionState.CONNECTED, controller.uiState.value.connectionState)
        controller.stop()
    }

    @Test
    fun interruptAssistantFlushesPlaybackInterruptsSessionAndClearsSpeakingState() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = audio,
        )

        controller.start()
        advanceUntilIdle()
        val session = provider.createdSessions.single()

        session.simulateAssistantAudio(byteArrayOf(1, 2, 3))
        advanceUntilIdle()
        assertTrue(controller.uiState.value.isAssistantSpeaking)

        controller.interruptAssistant()
        advanceUntilIdle()

        assertEquals(1, audio.flushCount)
        assertEquals(1, session.interruptCount)
        assertFalse(controller.uiState.value.isAssistantSpeaking)
        assertEquals(TutorConnectionState.CONNECTED, controller.uiState.value.connectionState)
    }

    @Test
    fun connectedSessionLogsElapsedSecondsOnceOnStop() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val recordedUsage = mutableListOf<Pair<String, Long>>()
        var currentTime = Instant.parse("2026-11-29T10:00:00Z")
        val usagePort = object : TutorUsagePort {
            override fun observeDailyUsageSeconds(modelName: String): Flow<Long> = flowOf(0L)
            override suspend fun addUsage(modelName: String, seconds: Long) {
                recordedUsage += modelName to seconds
            }
        }
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = audio,
            usagePort = usagePort,
            nowProvider = { currentTime },
        )

        controller.start()
        advanceUntilIdle()
        assertEquals(TutorConnectionState.CONNECTED, controller.uiState.value.connectionState)

        currentTime += 42.seconds
        controller.stop()
        advanceUntilIdle()
        controller.stop()
        advanceUntilIdle()

        assertEquals(listOf("grok-voice-3.0" to 42L), recordedUsage)
    }

    @Test
    fun failedConnectionBeforeConnectedDoesNotLogUsage() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val recordedUsage = mutableListOf<Pair<String, Long>>()
        val usagePort = object : TutorUsagePort {
            override fun observeDailyUsageSeconds(modelName: String): Flow<Long> = flowOf(0L)
            override suspend fun addUsage(modelName: String, seconds: Long) {
                recordedUsage += modelName to seconds
            }
        }
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(apiKey = null),
            provider = provider,
            audioController = audio,
            usagePort = usagePort,
        )

        controller.start()
        advanceUntilIdle()

        assertEquals(TutorConnectionState.ERROR, controller.uiState.value.connectionState)
        assertTrue(recordedUsage.isEmpty())
    }

    @Test
    fun sessionStartedTimestampIsSetOnFirstConnectClearedOnStopAndResetForNewSession() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        var currentTime = Instant.parse("2026-11-29T10:00:00Z")
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = FakeAudioController(),
            nowProvider = { currentTime },
        )

        assertNull(controller.uiState.value.sessionStartedAtEpochMs)

        controller.start()
        advanceUntilIdle()
        val firstStartedAt = currentTime.toEpochMilliseconds()
        assertEquals(firstStartedAt, controller.uiState.value.sessionStartedAtEpochMs)

        currentTime += 10.seconds
        provider.createdSessions.single().emitEvent(VoiceSessionEvent.Connected)
        advanceUntilIdle()
        assertEquals(firstStartedAt, controller.uiState.value.sessionStartedAtEpochMs)

        controller.stop()
        advanceUntilIdle()
        assertNull(controller.uiState.value.sessionStartedAtEpochMs)

        currentTime += 5.seconds
        controller.start()
        advanceUntilIdle()
        val secondStartedAt = currentTime.toEpochMilliseconds()
        assertEquals(secondStartedAt, controller.uiState.value.sessionStartedAtEpochMs)
        assertTrue(secondStartedAt > firstStartedAt)

        provider.createdSessions[1].emitEvent(VoiceSessionEvent.Disconnected())
        advanceUntilIdle()
        assertNull(controller.uiState.value.sessionStartedAtEpochMs)

        currentTime += 5.seconds
        controller.start()
        advanceUntilIdle()
        assertNotNull(controller.uiState.value.sessionStartedAtEpochMs)

        provider.createdSessions[2].simulateError("Fatal error", isRecoverable = false)
        advanceUntilIdle()
        assertNull(controller.uiState.value.sessionStartedAtEpochMs)
    }

    @Test
    fun transcriptEventsAccumulateInOrderAndResetOnNewSession() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = audio,
        )

        controller.start()
        advanceUntilIdle()
        val session = provider.createdSessions.single()

        session.emitEvent(VoiceSessionEvent.TranscriptReceived(TranscriptRole.USER, "  Hola  "))
        session.emitEvent(VoiceSessionEvent.TranscriptReceived(TranscriptRole.ASSISTANT, "   "))
        session.emitEvent(VoiceSessionEvent.TranscriptReceived(TranscriptRole.ASSISTANT, "¿Cómo estás?"))
        advanceUntilIdle()

        assertEquals(
            listOf(
                TranscriptTurn(TranscriptRole.USER, "Hola"),
                TranscriptTurn(TranscriptRole.ASSISTANT, "¿Cómo estás?"),
            ),
            controller.uiState.value.transcript,
        )

        controller.stop()
        advanceUntilIdle()
        assertTrue(controller.uiState.value.hasEndedSession)
        assertTrue(controller.uiState.value.canSummarize)

        controller.start()
        advanceUntilIdle()
        assertEquals(emptyList(), controller.uiState.value.transcript)
        assertFalse(controller.uiState.value.hasEndedSession)
        assertFalse(controller.uiState.value.canSummarize)
    }

    @Test
    fun stopWithSpeechActivityWaitsForPendingTranscriptUpToGraceWindow() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = audio,
        )

        controller.start()
        advanceUntilIdle()
        val session = provider.createdSessions.single()
        session.emitEvent(VoiceSessionEvent.UserSpeechStarted)
        advanceUntilIdle()

        val stopJob = launch {
            controller.stop()
        }
        kotlinx.coroutines.yield()

        assertTrue(controller.uiState.value.isFinalizingTranscript)
        assertTrue(controller.uiState.value.hasEndedSession)
        assertFalse(controller.uiState.value.canSummarize)

        session.emitEvent(VoiceSessionEvent.TranscriptReceived(TranscriptRole.USER, "Gracias"))
        stopJob.join()

        assertFalse(controller.uiState.value.isFinalizingTranscript)
        assertTrue(controller.uiState.value.canSummarize)
        assertEquals(listOf(TranscriptTurn(TranscriptRole.USER, "Gracias")), controller.uiState.value.transcript)
    }

    @Test
    fun startWithPreviousSessionSummaryIncludesItInSystemInstructions() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "grok_voice")
        val audio = FakeAudioController()
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings(),
            provider = provider,
            audioController = audio,
        )

        controller.start(previousSessionSummary = "Discussed ordering coffee in Madrid.")
        advanceUntilIdle()

        val instructions = provider.createdConfigs.single().systemInstructions
        assertContains(instructions, "In the last session, the following was discussed:")
        assertContains(instructions, "Discussed ordering coffee in Madrid.")
    }

    @Test
    fun usageReportedAccumulatesTokensAndCostAndRecordsStsMetricsOnStop() = runTest {
        val provider = FakeSpeechToSpeechProvider(id = "openai_realtime")
        val audio = FakeAudioController()
        var currentTime = Instant.parse("2026-11-29T10:00:00Z")
        val recorded = mutableListOf<Pair<String, de.franzsw.ststutor.core.usage.domain.UsageMetrics>>()
        val usagePort = object : TutorUsagePort {
            override fun observeDailyUsageSeconds(modelName: String): Flow<Long> = MutableStateFlow(0L)
            override suspend fun addUsage(modelName: String, seconds: Long) = Unit
            override suspend fun recordStsUsage(
                modelName: String,
                metrics: de.franzsw.ststutor.core.usage.domain.UsageMetrics,
            ) {
                recorded += modelName to metrics
            }

            override suspend fun computeStsCostUsd(
                providerId: String,
                modelName: String,
                metrics: de.franzsw.ststutor.core.usage.domain.UsageMetrics,
                reportedCostUsd: Double?,
            ): Double? = de.franzsw.ststutor.core.pricing.CostCalculator.calculateCostUsd(
                modelId = modelName,
                metrics = metrics,
                reportedCostUsd = reportedCostUsd,
            )
        }
        val controller = createController(
            testScope = backgroundScope,
            settings = defaultSettings().copy(providerId = "openai_realtime", modelName = "gpt-realtime-2.1"),
            provider = provider,
            audioController = audio,
            usagePort = usagePort,
            nowProvider = { currentTime },
        )

        controller.start()
        advanceUntilIdle()
        val fakeSession = provider.createdSessions.single()
        fakeSession.emitEvent(
            VoiceSessionEvent.UsageReported(
                inputTokens = 100L,
                outputTokens = 50L,
                audioInputTokens = 200L,
                audioOutputTokens = 100L,
                costUsd = 0.0125,
            ),
        )
        advanceUntilIdle()

        val midSession = controller.uiState.value.sessionUsage
        assertEquals(100L, midSession.inputTokens)
        assertEquals(50L, midSession.outputTokens)
        assertEquals(200L, midSession.audioInputTokens)
        assertEquals(100L, midSession.audioOutputTokens)
        assertEquals(0.0125, midSession.costUsd, 1e-9)

        currentTime = Instant.parse("2026-11-29T10:01:15Z")
        controller.stop()
        advanceUntilIdle()

        assertEquals(1, recorded.size)
        assertEquals("gpt-realtime-2.1", recorded.single().first)
        assertEquals(75L, recorded.single().second.seconds)
        assertEquals(450L, recorded.single().second.totalTokens)
        assertEquals(0.0125, recorded.single().second.costUsd, 1e-9)
    }

    private fun TestScope.createController(
        testScope: kotlinx.coroutines.CoroutineScope,
        settings: TutorSessionSettings,
        provider: FakeSpeechToSpeechProvider,
        audioController: FakeAudioController,
        vocabularyPort: TutorVocabularyPort = FakeTutorVocabularyPort(),
        usagePort: TutorUsagePort? = null,
        nowProvider: () -> Instant = { Instant.parse("2026-11-29T10:00:00Z") },
        settingsUpdates: StateFlow<TutorSessionSettings> = MutableStateFlow(settings),
    ): TutorSessionController {
        val settingsPort = object : TutorSettingsPort {
            override suspend fun getCurrentSettings(): TutorSessionSettings = settingsUpdates.value
            override fun observeSettings(): Flow<TutorSessionSettings> = settingsUpdates
            override suspend fun updateIncludeVocabularyInSession(enabled: Boolean) = Unit
            override suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean) = Unit
        }
        return TutorSessionController(
            settingsPort = settingsPort,
            vocabularyPort = vocabularyPort,
            providerRegistry = DefaultProviderRegistry(listOf(provider)),
            audioController = audioController,
            promptBuilder = TutorPromptBuilder(),
            toolExecutor = TutorToolExecutor(
                vocabularyPort = vocabularyPort,
                nowEpochMs = { 10_000L },
                idGenerator = { "id-1" },
            ),
            usagePort = usagePort,
            nowProvider = nowProvider,
            scope = kotlinx.coroutines.CoroutineScope(
                testScope.coroutineContext + kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler),
            ),
        )
    }

    private fun defaultSettings(
        providerId: String = "grok_voice",
        apiKey: String? = "test-api-key",
        includeVocabularyInSession: Boolean = true,
    ): TutorSessionSettings = TutorSessionSettings(
        targetLanguage = "es",
        userLanguage = "en",
        cefrLevelCode = "B1",
        providerId = providerId,
        modelName = "grok-voice-3.0",
        apiKey = apiKey,
        includeVocabularyInSession = includeVocabularyInSession,
    )

    private class FakeAudioController : AudioController {
        private val _isMuted = MutableStateFlow(false)
        override val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

        private val _capturedChunks = MutableSharedFlow<ByteArray>(
            extraBufferCapacity = 64,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
        override val capturedChunks: Flow<ByteArray> = _capturedChunks.asSharedFlow()

        var startCount: Int = 0
            private set
        var stopCount: Int = 0
            private set
        var flushCount: Int = 0
            private set
        val playedChunks = mutableListOf<ByteArray>()

        override suspend fun start(format: AudioFormat) {
            startCount++
        }

        override suspend fun stop() {
            stopCount++
        }

        override fun setMuted(muted: Boolean) {
            _isMuted.value = muted
        }

        override fun playAudioChunk(pcmBytes: ByteArray) {
            playedChunks.add(pcmBytes.copyOf())
        }

        override fun flushPlayback() {
            flushCount++
        }

        suspend fun emitCapturedChunk(pcmBytes: ByteArray) {
            _capturedChunks.emit(pcmBytes)
        }
    }

    private class FakeTutorVocabularyPort(
        private val initialSessionVocabulary: TutorSessionVocabulary = TutorSessionVocabulary(),
    ) : TutorVocabularyPort {
        private val words = mutableMapOf<String, TutorVocabularyEntry>()

        var sessionVocabularyRequests: Int = 0
            private set

        override suspend fun getSessionVocabulary(targetLanguage: String): TutorSessionVocabulary {
            sessionVocabularyRequests++
            return initialSessionVocabulary
        }

        override suspend fun addUnknownWord(
            term: String,
            targetLanguage: String,
            userLanguage: String,
            explanation: String,
        ): TutorVocabularyEntry {
            val key = term.trim().lowercase()
            val entry = TutorVocabularyEntry(
                id = "word-${words.size + 1}",
                term = term.trim(),
                explanation = explanation.trim(),
                practiceCount = 0,
                targetCount = 3,
            )
            words[key] = entry
            return entry
        }

        override suspend fun recordPracticeByTerm(
            term: String,
            targetLanguage: String,
            contextNote: String?,
        ): TutorPracticeOutcome? {
            val key = term.trim().lowercase()
            val existing = words[key] ?: return null
            val newCount = existing.practiceCount + 1
            val updated = existing.copy(practiceCount = newCount)
            words[key] = updated
            return TutorPracticeOutcome(
                term = updated.term,
                practiceCount = newCount,
                targetCount = updated.targetCount,
                movedToMaintenance = newCount >= updated.targetCount,
            )
        }
    }
}
