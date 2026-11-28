package de.franzsw.ststutor.livetutor.domain

data class VoiceSessionConfig(
    val modelName: String,
    val apiKey: String,
    val systemInstructions: String,
    val voiceId: String? = null,
    val audioFormat: AudioFormat = AudioFormat(),
    val tools: List<ToolDefinition> = emptyList(),
)
