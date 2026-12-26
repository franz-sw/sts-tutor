package de.franzsw.ststutor.chat.domain

import de.franzsw.ststutor.core.domain.ReasoningEffort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChatTurnOrchestratorTest {

    private class FakeSttProvider(var result: Result<String> = Result.success("Szia!")) : SpeechToTextProvider {
        var calls = 0
        override suspend fun transcribe(
            audioBytes: ByteArray,
            format: String,
            language: String,
            model: String,
            apiKey: String,
        ): Result<String> {
            calls++
            return result
        }
    }

    private class FakeAgentProvider(
        var result: Result<ChatAgentResponse> = Result.success(
            ChatAgentResponse(
                reply = "Szia! Hogy vagy ma?",
                corrections = listOf("Great job!"),
                savedVocabulary = listOf(ChatSavedVocabulary("szia", "hello")),
                practicedVocabulary = listOf(ChatPracticedVocabulary("ma", "today")),
            ),
        ),
    ) : ChatAgentProvider {
        var calls = 0
        var lastReasoningEffort: ReasoningEffort? = null
        var lastHistory: List<ChatHistoryMessage> = emptyList()
        override suspend fun generateTurn(
            providerId: String,
            systemPrompt: String,
            history: List<ChatHistoryMessage>,
            userMessage: String,
            model: String,
            apiKey: String,
            reasoningEffort: ReasoningEffort,
        ): Result<ChatAgentResponse> {
            calls++
            lastReasoningEffort = reasoningEffort
            lastHistory = history
            return result
        }
    }

    private class FakeTtsProvider(var result: Result<ByteArray> = Result.success(byteArrayOf(1, 2, 3))) : TextToSpeechProvider {
        var calls = 0
        override suspend fun synthesize(
            text: String,
            voiceId: String,
            language: String,
            model: String,
            apiKey: String,
        ): Result<ByteArray> {
            calls++
            return result
        }
    }

    private class FakeVocabularyPort : ChatVocabularyPort {
        var fetchCalls = 0
        val addedWords = mutableListOf<String>()
        val practicedWords = mutableListOf<String>()
        override suspend fun getSessionVocabulary(targetLanguage: String): ChatSessionVocabulary {
            fetchCalls++
            return ChatSessionVocabulary()
        }

        override suspend fun addUnknownWord(term: String, targetLanguage: String, userLanguage: String, explanation: String) {
            addedWords += term
        }

        override suspend fun recordPracticeByTerm(term: String, targetLanguage: String, contextNote: String?) {
            practicedWords += term
        }
    }

    private class FakeSessionRepository : ChatSessionRepository {
        val sessions = mutableMapOf<String, ChatSession>()
        val messages = mutableListOf<ChatMessage>()
        override fun observeSessions(): Flow<List<ChatSession>> = MutableStateFlow(sessions.values.toList())
        override fun observeSessionsByTargetLanguage(targetLanguage: String): Flow<List<ChatSession>> =
            MutableStateFlow(sessions.values.filter { it.targetLanguage == targetLanguage })
        override fun observeMessages(sessionId: String): Flow<List<ChatMessage>> =
            MutableStateFlow(messages.filter { it.sessionId == sessionId })
        override suspend fun getSession(sessionId: String): ChatSession? = sessions[sessionId]
        override suspend fun getSessionIdsByTargetLanguage(targetLanguage: String): List<String> =
            sessions.values.filter { it.targetLanguage == targetLanguage }.map { it.id }
        override suspend fun getMessages(sessionId: String): List<ChatMessage> = messages.filter { it.sessionId == sessionId }
        override suspend fun createSession(session: ChatSession) { sessions[session.id] = session }
        override suspend fun updateSessionTitleAndTimestamp(sessionId: String, title: String, updatedAtEpochMs: Long) {
            sessions[sessionId]?.let { sessions[sessionId] = it.copy(title = title, updatedAtEpochMs = updatedAtEpochMs) }
        }
        override suspend fun updateSessionTimestamp(sessionId: String, updatedAtEpochMs: Long) {
            sessions[sessionId]?.let { sessions[sessionId] = it.copy(updatedAtEpochMs = updatedAtEpochMs) }
        }
        override suspend fun insertMessage(message: ChatMessage) { messages += message }
        override suspend fun deleteSession(sessionId: String) { sessions.remove(sessionId) }
        override suspend fun deleteSessionsByTargetLanguage(targetLanguage: String) {
            sessions.entries.removeAll { it.value.targetLanguage == targetLanguage }
        }
    }

    private class FakeAudioStorage : ChatAudioStorage {
        val deletedFiles = mutableListOf<String>()
        override fun createUserAudioPath(sessionId: String, messageId: String, permanent: Boolean): String =
            "/tmp/$sessionId/$messageId.m4a"
        override fun saveAgentAudio(sessionId: String, messageId: String, mp3Bytes: ByteArray, permanent: Boolean): String =
            "/tmp/$sessionId/$messageId.mp3"
        override fun deleteSessionAudio(sessionId: String, permanent: Boolean) = Unit
        override fun deleteFile(path: String) { deletedFiles += path }
        override fun cleanupEphemeralAudio() = Unit
    }

    private fun readySettings(
        agentReasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
        contextMessageLimit: Int? = null,
    ) = ChatSettings(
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
        saveSessionPermanently = true,
        additionalSystemPrompt = "",
        isReadyForChat = true,
        agentReasoningEffort = agentReasoningEffort,
        contextMessageLimit = contextMessageLimit,
    )

    @Test
    fun voiceTurnRunsSttAgentTtsAutoTitlesPermanentSessionAndUpdatesVocabulary() = runTest {
        val stt = FakeSttProvider(Result.success("  Szia   barátom!  "))
        val agent = FakeAgentProvider()
        val tts = FakeTtsProvider()
        val vocab = FakeVocabularyPort()
        val repo = FakeSessionRepository()
        val storage = FakeAudioStorage()
        val session = ChatSession("s1", "New Session", "hu", true, 100L, 100L)
        repo.createSession(session)

        val orchestrator = ChatTurnOrchestrator(stt, agent, tts, ChatPromptBuilder(), vocab, repo, storage) { 200L }
        val stages = mutableListOf<ChatTurnStage>()
        val userMessages = mutableListOf<ChatMessage>()

        val result = orchestrator.submitVoiceTurn(
            session = session,
            isPermanent = true,
            isFirstUserMessage = true,
            history = emptyList(),
            userMessageId = "u1",
            agentMessageId = "a1",
            recordedClip = RecordedAudioClip("/tmp/s1/u1.m4a", 1500L, byteArrayOf(1, 2)),
            settings = readySettings(),
            onStageChanged = { stages += it },
            onUserMessageCreated = { userMessages += it },
        )

        assertTrue(result.isSuccess)
        assertEquals(listOf(ChatTurnStage.TRANSCRIBING, ChatTurnStage.THINKING, ChatTurnStage.SYNTHESIZING, ChatTurnStage.IDLE), stages)
        assertEquals(1, userMessages.size)
        assertEquals("Szia barátom!", repo.sessions["s1"]?.title)
        assertEquals(2, repo.messages.size)
        assertEquals(listOf("szia"), vocab.addedWords)
        assertEquals(listOf("ma"), vocab.practicedWords)
    }

    @Test
    fun textTurnBypassesSttAndSkipsVocabularyWhenDisabled() = runTest {
        val stt = FakeSttProvider()
        val agent = FakeAgentProvider()
        val tts = FakeTtsProvider()
        val vocab = FakeVocabularyPort()
        val repo = FakeSessionRepository()
        val storage = FakeAudioStorage()
        val session = ChatSession("s2", "New Session", "hu", includeVocabulary = false, 100L, 100L)

        val orchestrator = ChatTurnOrchestrator(stt, agent, tts, ChatPromptBuilder(), vocab, repo, storage) { 200L }
        val result = orchestrator.submitTextTurn(
            session = session,
            isPermanent = false,
            isFirstUserMessage = true,
            history = emptyList(),
            userMessageId = "u1",
            agentMessageId = "a1",
            userText = "Jó napot!",
            settings = readySettings(agentReasoningEffort = ReasoningEffort.LOW),
            onStageChanged = {},
            onUserMessageCreated = {},
        )

        assertTrue(result.isSuccess)
        assertEquals(0, stt.calls)
        assertEquals(1, agent.calls)
        assertEquals(ReasoningEffort.LOW, agent.lastReasoningEffort)
        assertEquals(1, tts.calls)
        assertEquals(0, vocab.fetchCalls)
        assertTrue(vocab.addedWords.isEmpty())
        assertTrue(repo.messages.isEmpty())
    }

    @Test
    fun contextMessageLimitTruncatesHistorySentToAgent() = runTest {
        val agent = FakeAgentProvider()
        val orchestrator = ChatTurnOrchestrator(
            FakeSttProvider(), agent, FakeTtsProvider(), ChatPromptBuilder(),
            FakeVocabularyPort(), FakeSessionRepository(), FakeAudioStorage(),
        )
        val session = ChatSession("s-context", "New Session", "hu", false, 100L, 100L)
        val history = listOf(
            ChatHistoryMessage(ChatMessageRole.USER, "one"),
            ChatHistoryMessage(ChatMessageRole.AGENT, "two"),
            ChatHistoryMessage(ChatMessageRole.USER, "three"),
            ChatHistoryMessage(ChatMessageRole.AGENT, "four"),
        )

        val limited = orchestrator.submitTextTurn(
            session = session,
            isPermanent = false,
            isFirstUserMessage = false,
            history = history,
            userMessageId = "u1",
            agentMessageId = "a1",
            userText = "five",
            settings = readySettings(contextMessageLimit = 2),
            onStageChanged = {},
            onUserMessageCreated = {},
        )
        assertTrue(limited.isSuccess)
        assertEquals(listOf("three", "four"), agent.lastHistory.map { it.text })

        val unlimited = orchestrator.submitTextTurn(
            session = session,
            isPermanent = false,
            isFirstUserMessage = false,
            history = history,
            userMessageId = "u2",
            agentMessageId = "a2",
            userText = "five",
            settings = readySettings(contextMessageLimit = null),
            onStageChanged = {},
            onUserMessageCreated = {},
        )
        assertTrue(unlimited.isSuccess)
        assertEquals(history, agent.lastHistory)
    }

    @Test
    fun sttFailureKeepsClipForResendAndSkipsAgentAndTts() = runTest {
        val stt = FakeSttProvider(Result.failure(IllegalStateException("Network error")))
        val agent = FakeAgentProvider()
        val tts = FakeTtsProvider()
        val storage = FakeAudioStorage()
        val session = ChatSession("s3", "New Session", "hu", true, 100L, 100L)

        val orchestrator = ChatTurnOrchestrator(
            stt, agent, tts, ChatPromptBuilder(), FakeVocabularyPort(), FakeSessionRepository(), storage,
        )
        val result = orchestrator.submitVoiceTurn(
            session = session,
            isPermanent = false,
            isFirstUserMessage = true,
            history = emptyList(),
            userMessageId = "u1",
            agentMessageId = "a1",
            recordedClip = RecordedAudioClip("/tmp/s3/u1.m4a", 1200L, byteArrayOf(1)),
            settings = readySettings(),
            onStageChanged = {},
            onUserMessageCreated = {},
        )

        assertTrue(result.isFailure)
        assertEquals(0, agent.calls)
        assertEquals(0, tts.calls)
        // Clip is retained so the caller can resend the voice turn.
        assertTrue(storage.deletedFiles.isEmpty())
    }

    @Test
    fun voiceAndTextTurnsRecordPerStepUsageAndAttachChatTurnUsage() = runTest {
        val recorded = mutableListOf<Triple<de.franzsw.ststutor.core.usage.domain.UsageCategory, String, de.franzsw.ststutor.core.usage.domain.UsageMetrics>>()
        val usagePort = object : ChatUsagePort {
            override fun observeDailyUsage() = kotlinx.coroutines.flow.emptyFlow<de.franzsw.ststutor.core.usage.domain.UsageMetrics>()
            override suspend fun computeAndRecord(
                category: de.franzsw.ststutor.core.usage.domain.UsageCategory,
                providerId: String,
                modelName: String,
                metrics: de.franzsw.ststutor.core.usage.domain.UsageMetrics,
                reportedCostUsd: Double?,
            ): de.franzsw.ststutor.core.usage.domain.UsageMetrics {
                val withCost = metrics.copy(costUsd = reportedCostUsd ?: 0.001)
                recorded += Triple(category, modelName, withCost)
                return withCost
            }
        }
        val agent = object : ChatAgentProvider {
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
                    reply = "Rendben!",
                    inputTokens = 120L,
                    outputTokens = 30L,
                    reportedCostUsd = 0.002,
                ),
            )
        }
        val orchestrator = ChatTurnOrchestrator(
            sttProvider = FakeSttProvider(Result.success("Szia")),
            agentProvider = agent,
            ttsProvider = FakeTtsProvider(),
            promptBuilder = ChatPromptBuilder(),
            vocabularyPort = FakeVocabularyPort(),
            sessionRepository = FakeSessionRepository(),
            audioStorage = FakeAudioStorage(),
            usagePort = usagePort,
        )
        val session = ChatSession("s4", "New Session", "hu", false, 100L, 100L)

        val voiceTurn = orchestrator.submitVoiceTurn(
            session = session,
            isPermanent = false,
            isFirstUserMessage = true,
            history = emptyList(),
            userMessageId = "u1",
            agentMessageId = "a1",
            recordedClip = RecordedAudioClip("/tmp/s4/u1.m4a", 2500L, byteArrayOf(1)),
            settings = readySettings(),
            onStageChanged = {},
            onUserMessageCreated = {},
        ).getOrThrow()

        assertEquals(
            listOf(
                de.franzsw.ststutor.core.usage.domain.UsageCategory.STT,
                de.franzsw.ststutor.core.usage.domain.UsageCategory.CHAT_AGENT,
                de.franzsw.ststutor.core.usage.domain.UsageCategory.TTS,
            ),
            recorded.map { it.first },
        )
        assertEquals(3L, voiceTurn.turnUsage?.stt?.seconds)
        assertEquals(120L, voiceTurn.turnUsage?.agent?.inputTokens)
        assertEquals(8L, voiceTurn.turnUsage?.tts?.characters)
        assertEquals(0.004, voiceTurn.turnUsage?.totalCostUsd!!, 1e-9)

        recorded.clear()
        val textTurn = orchestrator.submitTextTurn(
            session = session,
            isPermanent = false,
            isFirstUserMessage = false,
            history = emptyList(),
            userMessageId = "u2",
            agentMessageId = "a2",
            userText = "Köszi",
            settings = readySettings(),
            onStageChanged = {},
            onUserMessageCreated = {},
        ).getOrThrow()

        assertEquals(
            listOf(
                de.franzsw.ststutor.core.usage.domain.UsageCategory.CHAT_AGENT,
                de.franzsw.ststutor.core.usage.domain.UsageCategory.TTS,
            ),
            recorded.map { it.first },
        )
        assertEquals(null, textTurn.turnUsage?.stt)
        assertEquals(0.003, textTurn.turnUsage?.totalCostUsd!!, 1e-9)
    }
}
