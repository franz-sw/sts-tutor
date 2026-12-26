package de.franzsw.ststutor.chat.presentation

import de.franzsw.ststutor.chat.domain.ChatMessage
import de.franzsw.ststutor.chat.domain.ChatPlaybackState
import de.franzsw.ststutor.chat.domain.ChatSession
import de.franzsw.ststutor.chat.domain.ChatTurnStage
import de.franzsw.ststutor.core.usage.domain.UsageMetrics

data class ChatUiState(
    val isReadyForChat: Boolean = false,
    val includeVocabulary: Boolean = true,
    val saveSessionPermanently: Boolean = false,
    val savedSessions: List<ChatSession> = emptyList(),
    val activeSession: ChatSession? = null,
    val isActiveSessionPermanent: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val turnStage: ChatTurnStage = ChatTurnStage.IDLE,
    val playbackState: ChatPlaybackState = ChatPlaybackState(),
    val expandedTranscriptIds: Set<String> = emptySet(),
    val isRecording: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val isKeyboardInputVisible: Boolean = false,
    val textDraft: String = "",
    val targetLanguage: String = "hu",
    val cefrLevelCode: String = "B1",
    val autoPlayReplies: Boolean = true,
    val pendingDeleteSessionId: String? = null,
    val turnErrorMessage: String? = null,
    val canResendLastTurn: Boolean = false,
    val sessionUsage: UsageMetrics = UsageMetrics(),
    val dailyUsage: UsageMetrics = UsageMetrics(),
)
