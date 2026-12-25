package de.franzsw.ststutor.chat.domain

import kotlin.time.Clock

class ChatTurnOrchestrator(
    private val sttProvider: SpeechToTextProvider,
    private val agentProvider: ChatAgentProvider,
    private val ttsProvider: TextToSpeechProvider,
    private val promptBuilder: ChatPromptBuilder,
    private val vocabularyPort: ChatVocabularyPort,
    private val sessionRepository: ChatSessionRepository,
    private val audioStorage: ChatAudioStorage,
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
            audioStorage.deleteFile(recordedClip.filePath)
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
                audioStorage.deleteFile(recordedClip.filePath)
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

            runAgentAndTts(
                session = session,
                isPermanent = isPermanent,
                history = history,
                userText = transcript,
                agentMessageId = agentMessageId,
                settings = settings,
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
        val agentResponse = agentProvider.generateTurn(
            providerId = settings.agentProviderId,
            systemPrompt = systemPrompt,
            history = history,
            userMessage = userText,
            model = settings.agentModelName,
            apiKey = agentApiKey,
        ).getOrElse { error ->
            return Result.failure(error)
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
