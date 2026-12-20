package de.franzsw.ststutor.livetutor.presentation

import de.franzsw.ststutor.livetutor.domain.AudioPermissionState
import de.franzsw.ststutor.livetutor.domain.SessionSummary

sealed interface LiveTutorAction {
    data object StartSession : LiveTutorAction
    data object EndSession : LiveTutorAction
    data object RetrySession : LiveTutorAction
    data object ToggleMute : LiveTutorAction
    data object InterruptAssistant : LiveTutorAction
    data class DismissMinorIssue(val issueId: String) : LiveTutorAction
    data object DismissVocabularyBanner : LiveTutorAction
    data class AudioPermissionResult(val permissionState: AudioPermissionState) : LiveTutorAction
    data object ClearPermissionError : LiveTutorAction
    data class SetIncludeVocabularyInSession(val enabled: Boolean) : LiveTutorAction
    data class SetUseAdditionalSystemPrompt(val enabled: Boolean) : LiveTutorAction
    data object SummarizeSession : LiveTutorAction
    data object OpenPreviousSessionSheet : LiveTutorAction
    data object DismissPreviousSessionSheet : LiveTutorAction
    data class SelectPreviousSummary(val summary: SessionSummary) : LiveTutorAction
    data object ClearPreviousSummary : LiveTutorAction
}
