package de.franzsw.ststutor.chat.presentation

sealed interface ChatAction {
    data class ToggleIncludeVocabulary(val enabled: Boolean) : ChatAction
    data class ToggleSaveSessionPermanently(val enabled: Boolean) : ChatAction
    data object StartNewSession : ChatAction
    data class OpenSavedSession(val sessionId: String) : ChatAction
    data class RequestDeleteSession(val sessionId: String) : ChatAction
    data object DismissDeleteSession : ChatAction
    data object ConfirmDeleteSession : ChatAction
    data object ExitActiveSession : ChatAction

    data object StartRecording : ChatAction
    data object StopAndSendRecording : ChatAction
    data object CancelRecording : ChatAction

    data object OpenKeyboardInput : ChatAction
    data object CloseKeyboardInput : ChatAction
    data class UpdateTextDraft(val value: String) : ChatAction
    data object SendTextMessage : ChatAction
    data object ResendLastTurn : ChatAction

    data class TogglePlayPause(val messageId: String, val audioPath: String) : ChatAction
    data class ToggleTranscriptExpanded(val messageId: String) : ChatAction
}
