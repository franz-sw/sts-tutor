package de.franzsw.ststutor.chat.domain

import de.franzsw.ststutor.core.usage.domain.UsageMetrics

enum class ChatMessageRole {
    USER,
    AGENT,
}

enum class ChatInputType {
    AUDIO,
    TEXT,
}

enum class ChatTurnStage {
    IDLE,
    TRANSCRIBING,
    THINKING,
    SYNTHESIZING,
}

data class ChatSession(
    val id: String,
    val title: String,
    val targetLanguage: String,
    val includeVocabulary: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

data class ChatTurnUsage(
    val stt: UsageMetrics? = null,
    val agent: UsageMetrics? = null,
    val tts: UsageMetrics? = null,
) {
    val totalCostUsd: Double
        get() = (stt?.costUsd ?: 0.0) + (agent?.costUsd ?: 0.0) + (tts?.costUsd ?: 0.0)
}

data class ChatMessage(
    val id: String,
    val sessionId: String,
    val role: ChatMessageRole,
    val inputType: ChatInputType,
    val text: String,
    val corrections: List<String> = emptyList(),
    val audioPath: String? = null,
    val audioDurationMs: Long? = null,
    val createdAtEpochMs: Long,
    val turnUsage: ChatTurnUsage? = null,
)

data class ChatSavedVocabulary(
    val term: String,
    val explanation: String,
)

data class ChatPracticedVocabulary(
    val term: String,
    val contextNote: String? = null,
)

data class ChatAgentResponse(
    val reply: String,
    val corrections: List<String> = emptyList(),
    val savedVocabulary: List<ChatSavedVocabulary> = emptyList(),
    val practicedVocabulary: List<ChatPracticedVocabulary> = emptyList(),
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val reportedCostUsd: Double? = null,
)

data class ChatHistoryMessage(
    val role: ChatMessageRole,
    val text: String,
)

data class ChatPlaybackState(
    val playingMessageId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)
