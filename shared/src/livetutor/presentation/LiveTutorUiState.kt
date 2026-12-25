package de.franzsw.ststutor.livetutor.presentation

import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import de.franzsw.ststutor.livetutor.domain.MinorIssueFeedback
import de.franzsw.ststutor.livetutor.domain.SessionSummary
import de.franzsw.ststutor.livetutor.domain.TutorConnectionState
import de.franzsw.ststutor.livetutor.domain.VocabularyActivityNotification

enum class VoiceVisualState {
    Idle,
    Connecting,
    Listening,
    UserSpeaking,
    TutorSpeaking,
    Error,
}

data class LiveTutorUiState(
    val targetLanguage: String = "",
    val userLanguage: String = "",
    val cefrLevelCode: String = "",
    val modelName: String = "",
    val dailyUsageSeconds: Long = 0L,
    val dailyUsage: UsageMetrics = UsageMetrics(),
    val liveSessionUsage: UsageMetrics = UsageMetrics(),
    val isConfigured: Boolean = false,
    val includeVocabularyInSession: Boolean = true,
    val useAdditionalSystemPrompt: Boolean = true,
    val connectionState: TutorConnectionState = TutorConnectionState.DISCONNECTED,
    val voiceVisualState: VoiceVisualState = VoiceVisualState.Idle,
    val isMuted: Boolean = false,
    val isAssistantSpeaking: Boolean = false,
    val isUserSpeaking: Boolean = false,
    val visibleMinorIssues: List<MinorIssueFeedback> = emptyList(),
    val activeVocabularyBanner: VocabularyActivityNotification? = null,
    val errorMessage: String? = null,
    val permissionErrorMessage: String? = null,
    val isPermissionPermanentlyDenied: Boolean = false,
    val sessionStartedAtEpochMs: Long? = null,
    val showSummarizeSession: Boolean = false,
    val isSummarizing: Boolean = false,
    val summarizationError: String? = null,
    val lastSummaryUsage: UsageMetrics? = null,
    val savedSummaries: List<SessionSummary> = emptyList(),
    val selectedPreviousSummary: SessionSummary? = null,
    val isPreviousSessionSheetVisible: Boolean = false,
)
