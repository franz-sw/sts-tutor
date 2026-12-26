package de.franzsw.ststutor.livetutor.domain

import de.franzsw.ststutor.core.domain.ReasoningEffort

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
    /**
     * Vendor-agnostic reasoning effort for the realtime session.
     * [ReasoningEffort.AUTO] (the default) sends no reasoning parameter so
     * the provider/model default applies.
     */
    val reasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
)
