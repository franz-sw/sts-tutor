package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.livetutor.domain.AudioFormat
import de.franzsw.ststutor.livetutor.domain.PcmEncoding
import de.franzsw.ststutor.livetutor.domain.ToolDefinition
import de.franzsw.ststutor.livetutor.domain.TranscriptRole
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import de.franzsw.ststutor.livetutor.domain.VoiceSessionEvent
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

@OptIn(ExperimentalSerializationApi::class)
internal val grokJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

// --- Client -> Server events ---

@Serializable
internal data class GrokSessionUpdateEvent(
    val type: String = "session.update",
    val session: GrokSessionConfig,
)

@Serializable
internal data class GrokSessionConfig(
    val instructions: String,
    val voice: String? = null,
    @SerialName("input_audio_format")
    val inputAudioFormat: String = "pcm16",
    @SerialName("output_audio_format")
    val outputAudioFormat: String = "pcm16",
    @SerialName("turn_detection")
    val turnDetection: GrokTurnDetection = GrokTurnDetection(),
    val tools: List<GrokToolDefinition> = emptyList(),
    val audio: GrokAudioConfig? = null,
    val reasoning: GrokReasoningConfig? = null,
)

@Serializable
internal data class GrokReasoningConfig(
    val effort: String,
)

@Serializable
internal data class GrokAudioConfig(
    val input: GrokAudioInputConfig? = null,
)

@Serializable
internal data class GrokAudioInputConfig(
    val transcription: GrokTranscriptionConfig? = null,
)

@Serializable
internal data class GrokTranscriptionConfig(
    @SerialName("language_hint")
    val languageHint: String? = null,
)

@Serializable
internal data class GrokTurnDetection(
    val type: String = "server_vad",
)

@Serializable
internal data class GrokToolDefinition(
    val type: String = "function",
    val name: String,
    val description: String,
    val parameters: JsonObject,
)

@Serializable
internal data class GrokInputAudioBufferAppendEvent(
    val type: String = "input_audio_buffer.append",
    val audio: String,
)

@Serializable
internal data class GrokConversationItemCreateEvent(
    val type: String = "conversation.item.create",
    val item: GrokFunctionCallOutputItem,
)

@Serializable
internal data class GrokFunctionCallOutputItem(
    val type: String = "function_call_output",
    @SerialName("call_id")
    val callId: String,
    val output: String,
)

@Serializable
internal data class GrokResponseCreateEvent(
    val type: String = "response.create",
)

@Serializable
internal data class GrokResponseCancelEvent(
    val type: String = "response.cancel",
)

// --- Server -> Client payloads ---

@Serializable
internal data class GrokServerTypeEnvelope(
    val type: String,
)

@Serializable
internal data class GrokAudioDeltaPayload(
    val type: String = "",
    val delta: String = "",
    @SerialName("response_id")
    val responseId: String? = null,
    @SerialName("item_id")
    val itemId: String? = null,
)

@Serializable
internal data class GrokResponseDonePayload(
    val type: String = "",
    @SerialName("response_id")
    val responseId: String? = null,
    val response: GrokResponseBody? = null,
)

@Serializable
internal data class GrokResponseBody(
    val id: String? = null,
    val usage: GrokResponseUsage? = null,
)

@Serializable
internal data class GrokResponseUsage(
    @SerialName("input_tokens")
    val inputTokens: Long = 0L,
    @SerialName("output_tokens")
    val outputTokens: Long = 0L,
    @SerialName("input_token_details")
    val inputTokenDetails: GrokTokenDetails? = null,
    @SerialName("output_token_details")
    val outputTokenDetails: GrokTokenDetails? = null,
    val cost: Double? = null,
) {
    fun toUsageReported(): VoiceSessionEvent.UsageReported? {
        val audioIn = (inputTokenDetails?.audioTokens ?: 0L).coerceAtLeast(0L)
        val textIn = (inputTokenDetails?.textTokens ?: (inputTokens - audioIn)).coerceAtLeast(0L)
        val audioOut = (outputTokenDetails?.audioTokens ?: 0L).coerceAtLeast(0L)
        val textOut = (outputTokenDetails?.textTokens ?: (outputTokens - audioOut)).coerceAtLeast(0L)
        val validCost = cost?.takeIf { it.isFinite() && it >= 0.0 }
        if (textIn == 0L && textOut == 0L && audioIn == 0L && audioOut == 0L && validCost == null) {
            return null
        }
        return VoiceSessionEvent.UsageReported(
            inputTokens = textIn,
            outputTokens = textOut,
            audioInputTokens = audioIn,
            audioOutputTokens = audioOut,
            costUsd = validCost,
        )
    }
}

@Serializable
internal data class GrokTokenDetails(
    @SerialName("text_tokens")
    val textTokens: Long? = null,
    @SerialName("audio_tokens")
    val audioTokens: Long? = null,
)

@Serializable
internal data class GrokFunctionCallDonePayload(
    val type: String = "",
    @SerialName("call_id")
    val callId: String = "",
    val name: String = "",
    val arguments: String = "{}",
)

@Serializable
internal data class GrokTranscriptDonePayload(
    val type: String = "",
    val transcript: String = "",
    @SerialName("item_id")
    val itemId: String? = null,
    @SerialName("response_id")
    val responseId: String? = null,
)

@Serializable
internal data class GrokErrorPayload(
    val type: String = "",
    val error: GrokErrorDetail? = null,
)

@Serializable
internal data class GrokErrorDetail(
    val type: String? = null,
    val code: String? = null,
    val message: String? = null,
)

internal sealed interface GrokServerEvent {
    data class AudioDelta(
        val deltaBase64: String,
        val responseId: String? = null,
    ) : GrokServerEvent

    data class AudioDone(
        val responseId: String? = null,
    ) : GrokServerEvent

    data class ResponseDone(
        val usage: VoiceSessionEvent.UsageReported? = null,
    ) : GrokServerEvent

    data object SpeechStarted : GrokServerEvent

    data object SpeechStopped : GrokServerEvent

    data class FunctionCallDone(
        val callId: String,
        val name: String,
        val argumentsJson: String,
    ) : GrokServerEvent

    data class TranscriptCompleted(
        val role: TranscriptRole,
        val transcript: String,
    ) : GrokServerEvent

    data class Error(
        val message: String,
        val code: String? = null,
        val errorType: String? = null,
    ) : GrokServerEvent

    data class Unknown(
        val type: String,
    ) : GrokServerEvent
}

internal fun parseGrokServerEvent(rawJson: String): GrokServerEvent {
    val envelope = grokJson.decodeFromString<GrokServerTypeEnvelope>(rawJson)
    return when (envelope.type) {
        "response.output_audio.delta",
        "response.audio.delta",
        -> {
            val payload = grokJson.decodeFromString<GrokAudioDeltaPayload>(rawJson)
            GrokServerEvent.AudioDelta(
                deltaBase64 = payload.delta,
                responseId = payload.responseId,
            )
        }

        "response.output_audio.done",
        "response.audio.done",
        -> {
            val payload = grokJson.decodeFromString<GrokResponseDonePayload>(rawJson)
            GrokServerEvent.AudioDone(responseId = payload.responseId)
        }

        "response.done" -> {
            val payload = grokJson.decodeFromString<GrokResponseDonePayload>(rawJson)
            GrokServerEvent.ResponseDone(usage = payload.response?.usage?.toUsageReported())
        }
        "input_audio_buffer.speech_started" -> GrokServerEvent.SpeechStarted
        "input_audio_buffer.speech_stopped" -> GrokServerEvent.SpeechStopped

        "response.function_call_arguments.done" -> {
            val payload = grokJson.decodeFromString<GrokFunctionCallDonePayload>(rawJson)
            GrokServerEvent.FunctionCallDone(
                callId = payload.callId,
                name = payload.name,
                argumentsJson = payload.arguments,
            )
        }

        "conversation.item.input_audio_transcription.completed" -> {
            val payload = grokJson.decodeFromString<GrokTranscriptDonePayload>(rawJson)
            GrokServerEvent.TranscriptCompleted(
                role = TranscriptRole.USER,
                transcript = payload.transcript,
            )
        }

        "response.output_audio_transcript.done",
        "response.audio_transcript.done",
        -> {
            val payload = grokJson.decodeFromString<GrokTranscriptDonePayload>(rawJson)
            GrokServerEvent.TranscriptCompleted(
                role = TranscriptRole.ASSISTANT,
                transcript = payload.transcript,
            )
        }

        "error" -> {
            val payload = grokJson.decodeFromString<GrokErrorPayload>(rawJson)
            GrokServerEvent.Error(
                message = payload.error?.message ?: "Unknown Grok Realtime error",
                code = payload.error?.code,
                errorType = payload.error?.type,
            )
        }

        else -> GrokServerEvent.Unknown(type = envelope.type)
    }
}

internal fun VoiceSessionConfig.toGrokSessionUpdateEvent(): GrokSessionUpdateEvent =
    GrokSessionUpdateEvent(
        session = GrokSessionConfig(
            instructions = systemInstructions,
            voice = voiceId?.takeIf { it.isNotBlank() },
            inputAudioFormat = audioFormat.toGrokFormatString(),
            outputAudioFormat = audioFormat.toGrokFormatString(),
            turnDetection = GrokTurnDetection(type = "server_vad"),
            tools = tools.map { it.toGrokToolDefinition() },
            audio = toGrokAudioConfig(),
            reasoning = reasoningEffort.toGrokReasoningConfig(),
        ),
    )

/**
 * Grok Voice only accepts the binary `"high"` (default) / `"none"` scale:
 * [ReasoningEffort.NONE] disables reasoning, any other explicit effort
 * enables `"high"`, and [ReasoningEffort.AUTO] omits the field entirely.
 */
internal fun ReasoningEffort.toGrokReasoningConfig(): GrokReasoningConfig? = when (this) {
    ReasoningEffort.AUTO -> null
    ReasoningEffort.NONE -> GrokReasoningConfig(effort = "none")
    else -> GrokReasoningConfig(effort = "high")
}

private fun VoiceSessionConfig.toGrokAudioConfig(): GrokAudioConfig? {
    val hint = language.toGrokLanguageHint() ?: return null
    return GrokAudioConfig(
        input = GrokAudioInputConfig(
            transcription = GrokTranscriptionConfig(languageHint = hint),
        ),
    )
}

/**
 * Maps the tutor target language to the BCP-47 tag xAI expects for
 * `audio.input.transcription.language_hint` (see
 * https://docs.x.ai/developers/model-capabilities/audio/speech-to-speech#language-hint).
 *
 * Returns `null` for blank / unrecognizable values so the server falls back to
 * automatic language detection instead of failing on a bad tag.
 *
 * - Bare codes that xAI only accepts with a region variant are expanded:
 *   `es` -> `es-ES`, `pt` -> `pt-PT`, `ar` -> `ar-EG`.
 * - Already-tagged values (`es-MX`, `pt-BR`, …) are preserved, case-normalized
 *   to `language-REGION` and with `_` accepted as a separator.
 * - English display names (settings UI accepts "name or ISO code") are mapped
 *   to codes. Any other 2-3 letter code is passed through lowercased
 *   (e.g. `hu`, even though xAI doesn't list it — unrecognized codes are
 *   silently ignored server-side, so this is safe and future-proof).
 */
internal fun String?.toGrokLanguageHint(): String? {
    val raw = this?.trim()?.replace('_', '-')?.takeIf { it.isNotEmpty() } ?: return null

    if (raw.contains('-')) {
        val parts = raw.split('-').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 2 || parts.any { part -> part.any { !it.isLetterOrDigit() } }) {
            return null
        }
        val normalized = buildString {
            append(parts[0].lowercase())
            parts.drop(1).forEach { part ->
                append('-')
                append(part.uppercase())
            }
        }
        return normalized
    }

    val lower = raw.lowercase()
    if (lower.any { !it.isLetter() }) return null

    // English language names accepted by the settings UI -> BCP-47.
    when (lower) {
        "english" -> return "en"
        "hungarian" -> return "hu"
        "spanish" -> return "es-ES"
        "french" -> return "fr"
        "german" -> return "de"
        "japanese" -> return "ja"
        "portuguese" -> return "pt-PT"
        "arabic" -> return "ar-EG"
        "bengali" -> return "bn"
        "chinese", "mandarin" -> return "zh"
        "hindi" -> return "hi"
        "indonesian" -> return "id"
        "italian" -> return "it"
        "korean" -> return "ko"
        "russian" -> return "ru"
        "turkish" -> return "tr"
        "vietnamese" -> return "vi"
    }

    return when (lower) {
        "es" -> "es-ES"
        "pt" -> "pt-PT"
        "ar" -> "ar-EG"
        else -> if (lower.length in 2..3) lower else null
    }
}

internal fun AudioFormat.toGrokFormatString(): String = when (encoding) {
    PcmEncoding.PCM_16BIT -> "pcm16"
}

internal fun ToolDefinition.toGrokToolDefinition(): GrokToolDefinition =
    GrokToolDefinition(
        type = "function",
        name = name,
        description = description,
        parameters = parameters,
    )
