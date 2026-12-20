package de.franzsw.ststutor.livetutor.domain

data class ModelOption(
    val id: String,
    val displayName: String,
)

interface SpeechToSpeechProvider {
    val id: String
    val displayName: String
    val supportedModels: List<ModelOption>
    val defaultModelName: String
    val supportedSummarizationModels: List<ModelOption>
    val defaultSummarizationModelName: String

    fun createSession(config: VoiceSessionConfig): RealtimeVoiceSession
}
