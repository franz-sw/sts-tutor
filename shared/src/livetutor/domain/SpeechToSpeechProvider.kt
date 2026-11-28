package de.franzsw.ststutor.livetutor.domain

interface SpeechToSpeechProvider {
    val id: String
    val displayName: String

    fun createSession(config: VoiceSessionConfig): RealtimeVoiceSession
}
