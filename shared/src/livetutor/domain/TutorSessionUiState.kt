package de.franzsw.ststutor.livetutor.domain

import de.franzsw.ststutor.core.usage.domain.UsageMetrics

enum class TutorConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR,
}

data class MinorIssueFeedback(
    val id: String,
    val userUtterance: String,
    val correctedUtterance: String,
    val explanationInUserLanguage: String,
    val category: String,
    val timestampEpochMs: Long,
)

data class VocabularyActivityNotification(
    val id: String,
    val term: String,
    val message: String,
    val timestampEpochMs: Long,
)

data class TutorSessionUiState(
    val connectionState: TutorConnectionState = TutorConnectionState.DISCONNECTED,
    val isAssistantSpeaking: Boolean = false,
    val isUserSpeaking: Boolean = false,
    val isMuted: Boolean = false,
    val minorIssues: List<MinorIssueFeedback> = emptyList(),
    val vocabularyNotifications: List<VocabularyActivityNotification> = emptyList(),
    val transcript: List<TranscriptTurn> = emptyList(),
    val isFinalizingTranscript: Boolean = false,
    val hasEndedSession: Boolean = false,
    val errorMessage: String? = null,
    val sessionStartedAtEpochMs: Long? = null,
    val sessionUsage: UsageMetrics = UsageMetrics(),
) {
    val canSummarize: Boolean
        get() = hasEndedSession && !isFinalizingTranscript && transcript.isNotEmpty()
}
