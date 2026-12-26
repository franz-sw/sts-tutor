package de.franzsw.ststutor.chat.domain

import de.franzsw.ststutor.core.pricing.CostCalculator
import de.franzsw.ststutor.core.usage.domain.UsageCategory
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import kotlin.time.Clock

class ChatTurnOrchestrator(
    private val sttProvider: SpeechToTextProvider,
    private val agentProvider: ChatAgentProvider,
    private val ttsProvider: TextToSpeechProvider,
    private val promptBuilder: ChatPromptBuilder,
    private val vocabularyPort: ChatVocabularyPort,
    private val sessionRepository: ChatSessionRepository,
    private val audioStorage: ChatAudioStorage,
    private val usagePort: ChatUsagePort? = null,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {

    suspend fun submitVoiceTurn(
        session: ChatSession,
        isPermanent: Boolean,
        isFirstUserMessage: Boolean,
        history: List<ChatHistoryMessage>,
        userMessageId: String,
        agentMessageId: String,
        recordedClip: RecordedAudioClip,
        settings: ChatSettings,
        onStageChanged: (ChatTurnStage) -> Unit,
        onUserMessageCreated: (ChatMessage) -> Unit,
    ): Result<ChatMessage> {
        val sttApiKey = settings.sttApiKey?.trim().orEmpty()
        if (!settings.isReadyForChat || sttApiKey.isEmpty()) {
            // Keep the clip: the caller retains it so the turn can be resent after fixing settings.
            return Result.failure(IllegalStateException("Chat settings are incomplete. Please configure OpenRouter and Agent API keys."))
        }

        return try {
            onStageChanged(ChatTurnStage.TRANSCRIBING)
            val transcriptResult = sttProvider.transcribe(
                audioBytes = recordedClip.bytes,
                format = "m4a",
                language = settings.targetLanguage,
                model = settings.sttModelName,
                apiKey = sttApiKey,
            )
            val transcript = transcriptResult.getOrElse { error ->
                // Keep the clip: the caller retains it so the turn can be resent.
                return Result.failure(error)
            }

            val userCreatedAt = nowEpochMs()
            val userMessage = ChatMessage(
                id = userMessageId,
                sessionId = session.id,
                role = ChatMessageRole.USER,
                inputType = ChatInputType.AUDIO,
                text = transcript,
                audioPath = recordedClip.filePath,
                audioDurationMs = recordedClip.durationMs,
                createdAtEpochMs = userCreatedAt,
            )
            persistUserMessageIfNeeded(
                session = session,
                isPermanent = isPermanent,
                isFirstUserMessage = isFirstUserMessage,
                userMessage = userMessage,
            )
            onUserMessageCreated(userMessage)

            val sttSeconds = if (recordedClip.durationMs > 0L) {
                ((recordedClip.durationMs + 999L) / 1000L).coerceAtLeast(1L)
            } else {
                0L
            }
            val sttUsage = if (sttSeconds > 0L) {
                val rawStt = UsageMetrics(seconds = sttSeconds)
                usagePort?.computeAndRecord(
                    category = UsageCategory.STT,
                    providerId = settings.sttProviderId,
                    modelName = settings.sttModelName,
                    metrics = rawStt,
                ) ?: rawStt.copy(
                    costUsd = CostCalculator.calculateCostUsd(settings.sttModelName, rawStt) ?: 0.0,
                )
            } else {
                null
            }

            runAgentAndTts(
                session = session,
                isPermanent = isPermanent,
                history = history,
                userText = transcript,
                agentMessageId = agentMessageId,
                settings = settings,
                sttUsage = sttUsage,
                onStageChanged = onStageChanged,
            )
        } finally {
            onStageChanged(ChatTurnStage.IDLE)
        }
    }

    suspend fun submitTextTurn(
        session: ChatSession,
        isPermanent: Boolean,
        isFirstUserMessage: Boolean,
        history: List<ChatHistoryMessage>,
        userMessageId: String,
        agentMessageId: String,
        userText: String,
        settings: ChatSettings,
        onStageChanged: (ChatTurnStage) -> Unit,
        onUserMessageCreated: (ChatMessage) -> Unit,
    ): Result<ChatMessage> {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Message cannot be blank."))
        }
        if (!settings.isReadyForChat) {
            return Result.failure(IllegalStateException("Chat settings are incomplete. Please configure OpenRouter and Agent API keys."))
        }

        return try {
            val userCreatedAt = nowEpochMs()
            val userMessage = ChatMessage(
                id = userMessageId,
                sessionId = session.id,
                role = ChatMessageRole.USER,
                inputType = ChatInputType.TEXT,
                text = trimmed,
                createdAtEpochMs = userCreatedAt,
            )
            persistUserMessageIfNeeded(
                session = session,
                isPermanent = isPermanent,
                isFirstUserMessage = isFirstUserMessage,
                userMessage = userMessage,
            )
            onUserMessageCreated(userMessage)

            runAgentAndTts(
                session = session,
                isPermanent = isPermanent,
                history = history,
                userText = trimmed,
                agentMessageId = agentMessageId,
                settings = settings,
                onStageChanged = onStageChanged,
            )
        } finally {
            onStageChanged(ChatTurnStage.IDLE)
        }
    }

    /**
     * Resends a turn whose user message already exists (created and persisted by the
     * original [submitTextTurn]/[submitVoiceTurn] call). [history] must exclude that
     * user message — [userText] is appended by the agent provider, so including it
     * in both places would send it twice. No user message is created or persisted here.
     */
    suspend fun submitAgentTurnForExistingUserMessage(
        session: ChatSession,
        isPermanent: Boolean,
        history: List<ChatHistoryMessage>,
        userText: String,
        agentMessageId: String,
        settings: ChatSettings,
        sttUsage: UsageMetrics? = null,
        onStageChanged: (ChatTurnStage) -> Unit,
    ): Result<ChatMessage> {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Message cannot be blank."))
        }
        if (!settings.isReadyForChat) {
            return Result.failure(IllegalStateException("Chat settings are incomplete. Please configure OpenRouter and Agent API keys."))
        }

        return try {
            runAgentAndTts(
                session = session,
                isPermanent = isPermanent,
                history = history,
                userText = trimmed,
                agentMessageId = agentMessageId,
                settings = settings,
                sttUsage = sttUsage,
                onStageChanged = onStageChanged,
            )
        } finally {
            onStageChanged(ChatTurnStage.IDLE)
        }
    }

    private suspend fun persistUserMessageIfNeeded(
        session: ChatSession,
        isPermanent: Boolean,
        isFirstUserMessage: Boolean,
        userMessage: ChatMessage,
    ) {
        if (!isPermanent) return
        sessionRepository.insertMessage(userMessage)
        if (isFirstUserMessage) {
            sessionRepository.updateSessionTitleAndTimestamp(
                sessionId = session.id,
                title = generateSessionTitle(userMessage.text),
                updatedAtEpochMs = userMessage.createdAtEpochMs,
            )
        } else {
            sessionRepository.updateSessionTimestamp(
                sessionId = session.id,
                updatedAtEpochMs = userMessage.createdAtEpochMs,
            )
        }
    }

    private suspend fun runAgentAndTts(
        session: ChatSession,
        isPermanent: Boolean,
        history: List<ChatHistoryMessage>,
        userText: String,
        agentMessageId: String,
        settings: ChatSettings,
        sttUsage: UsageMetrics? = null,
        onStageChanged: (ChatTurnStage) -> Unit,
    ): Result<ChatMessage> {
        val agentApiKey = settings.agentApiKey?.trim().orEmpty()
        val ttsApiKey = settings.ttsApiKey?.trim().orEmpty()
        if (agentApiKey.isEmpty() || ttsApiKey.isEmpty()) {
            return Result.failure(IllegalStateException("Missing API key for Chat Agent or TTS."))
        }

        onStageChanged(ChatTurnStage.THINKING)
        val vocabulary = if (session.includeVocabulary) {
            vocabularyPort.getSessionVocabulary(settings.targetLanguage)
        } else {
            ChatSessionVocabulary()
        }
        val systemPrompt = promptBuilder.build(
            targetLanguage = settings.targetLanguage,
            userLanguage = settings.userLanguage,
            cefrLevelCode = settings.cefrLevelCode,
            additionalSystemPrompt = settings.additionalSystemPrompt,
            includeVocabulary = session.includeVocabulary,
            vocabulary = vocabulary,
        )
        val contextHistory = settings.contextMessageLimit
            ?.takeIf { it > 0 }
            ?.let { history.takeLast(it) }
            ?: history
        val agentResponse = agentProvider.generateTurn(
            providerId = settings.agentProviderId,
            systemPrompt = systemPrompt,
            history = contextHistory,
            userMessage = userText,
            model = settings.agentModelName,
            apiKey = agentApiKey,
            reasoningEffort = settings.agentReasoningEffort,
        ).getOrElse { error ->
            return Result.failure(error)
        }

        val agentRaw = UsageMetrics(
            inputTokens = agentResponse.inputTokens,
            outputTokens = agentResponse.outputTokens,
        )
        val agentUsage = if (!agentRaw.isZero || agentResponse.reportedCostUsd != null) {
            usagePort?.computeAndRecord(
                category = UsageCategory.CHAT_AGENT,
                providerId = settings.agentProviderId,
                modelName = settings.agentModelName,
                metrics = agentRaw,
                reportedCostUsd = agentResponse.reportedCostUsd,
            ) ?: agentRaw.copy(
                costUsd = CostCalculator.calculateCostUsd(
                    modelId = settings.agentModelName,
                    metrics = agentRaw,
                    reportedCostUsd = agentResponse.reportedCostUsd,
                ) ?: 0.0,
            )
        } else {
            null
        }

        onStageChanged(ChatTurnStage.SYNTHESIZING)
        val mp3Bytes = ttsProvider.synthesize(
            text = agentResponse.reply,
            voiceId = settings.ttsVoiceId,
            language = settings.targetLanguage,
            model = settings.ttsModelName,
            apiKey = ttsApiKey,
        ).getOrElse { error ->
            return Result.failure(error)
        }

        val ttsChars = agentResponse.reply.length.toLong()
        val ttsUsage = if (ttsChars > 0L) {
            val ttsRaw = UsageMetrics(characters = ttsChars)
            usagePort?.computeAndRecord(
                category = UsageCategory.TTS,
                providerId = settings.ttsProviderId,
                modelName = settings.ttsModelName,
                metrics = ttsRaw,
            ) ?: ttsRaw.copy(
                costUsd = CostCalculator.calculateCostUsd(settings.ttsModelName, ttsRaw) ?: 0.0,
            )
        } else {
            null
        }

        val audioPath = audioStorage.saveAgentAudio(
            sessionId = session.id,
            messageId = agentMessageId,
            mp3Bytes = mp3Bytes,
            permanent = isPermanent,
        )
        val agentCreatedAt = nowEpochMs()
        val agentMessage = ChatMessage(
            id = agentMessageId,
            sessionId = session.id,
            role = ChatMessageRole.AGENT,
            inputType = ChatInputType.AUDIO,
            text = agentResponse.reply,
            corrections = agentResponse.corrections,
            audioPath = audioPath,
            audioDurationMs = null,
            createdAtEpochMs = agentCreatedAt,
            turnUsage = ChatTurnUsage(
                stt = sttUsage,
                agent = agentUsage,
                tts = ttsUsage,
            ),
        )

        if (isPermanent) {
            sessionRepository.insertMessage(agentMessage)
            sessionRepository.updateSessionTimestamp(
                sessionId = session.id,
                updatedAtEpochMs = agentCreatedAt,
            )
        }

        if (session.includeVocabulary) {
            agentResponse.savedVocabulary.forEach { saved ->
                vocabularyPort.addUnknownWord(
                    term = saved.term,
                    targetLanguage = settings.targetLanguage,
                    userLanguage = settings.userLanguage,
                    explanation = saved.explanation,
                )
            }
            agentResponse.practicedVocabulary.forEach { practiced ->
                vocabularyPort.recordPracticeByTerm(
                    term = practiced.term,
                    targetLanguage = settings.targetLanguage,
                    contextNote = practiced.contextNote,
                )
            }
        }

        return Result.success(agentMessage)
    }

    companion object {
        fun generateSessionTitle(
            firstMessage: String,
            maxLength: Int = 48,
        ): String {
            val normalized = firstMessage.trim().replace(Regex("\\s+"), " ")
            if (normalized.isEmpty()) return "Chat Session"
            return if (normalized.length <= maxLength) {
                normalized
            } else {
                normalized.take(maxLength - 1).trimEnd() + "…"
            }
        }
    }
}
