package de.franzsw.ststutor.livetutor.domain

data class VoiceSessionConfig(
    val modelName: String,
    val apiKey: String,
    val systemInstructions: String,
    val voiceId: String? = null,
    /**
     * Target language the user will practice in (ISO 639-1 code or BCP-47 tag
     * such as `de`, `es`, or `es-MX`). Providers SHOULD use it to bias
     * input speech recognition toward that language; `null`/blank means no hint.
     */
    val language: String? = null,
    val audioFormat: AudioFormat = AudioFormat(),
    val tools: List<ToolDefinition> = emptyList(),
)
