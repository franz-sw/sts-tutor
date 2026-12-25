package de.franzsw.ststutor.livetutor.domain

enum class TranscriptRole {
    USER,
    ASSISTANT,
}

sealed interface VoiceSessionEvent {
    data object Connected : VoiceSessionEvent

    data class Disconnected(val reason: String? = null) : VoiceSessionEvent

    data class AudioOutputChunk(val pcmBytes: ByteArray) : VoiceSessionEvent {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is AudioOutputChunk) return false
            return pcmBytes.contentEquals(other.pcmBytes)
        }

        override fun hashCode(): Int = pcmBytes.contentHashCode()
    }

    data object UserSpeechStarted : VoiceSessionEvent

    data object UserSpeechStopped : VoiceSessionEvent

    data class AssistantSpeakingStateChanged(val isSpeaking: Boolean) : VoiceSessionEvent

    data class ToolCallRequested(val request: ToolCallRequest) : VoiceSessionEvent

    data class TranscriptReceived(
        val role: TranscriptRole,
        val text: String,
    ) : VoiceSessionEvent

    data class UsageReported(
        val inputTokens: Long = 0L,
        val outputTokens: Long = 0L,
        val audioInputTokens: Long = 0L,
        val audioOutputTokens: Long = 0L,
        val costUsd: Double? = null,
    ) : VoiceSessionEvent

    data class Error(
        val message: String,
        val isRecoverable: Boolean = true,
        val cause: Throwable? = null,
    ) : VoiceSessionEvent
}
