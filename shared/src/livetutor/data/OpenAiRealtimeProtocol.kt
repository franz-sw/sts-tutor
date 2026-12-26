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
internal val openAiJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

// --- Client -> Server events (OpenAI GA Realtime API) ---

@Serializable
internal data class OpenAiSessionUpdateEvent(
    val type: String = "session.update",
    val session: OpenAiSessionConfig,
)

@Serializable
internal data class OpenAiSessionConfig(
    val type: String = "realtime",
    val instructions: String,
    val audio: OpenAiAudioConfig,
    @SerialName("input_audio_transcription")
    val inputAudioTranscription: OpenAiInputAudioTranscriptionConfig = OpenAiInputAudioTranscriptionConfig(),
    val tools: List<OpenAiToolDefinition> = emptyList(),
    val reasoning: OpenAiReasoningConfig? = null,
)

@Serializable
internal data class OpenAiReasoningConfig(
    val effort: String,
)

@Serializable
internal data class OpenAiInputAudioTranscriptionConfig(
    val model: String = "gpt-4o-mini-transcribe",
)

@Serializable
internal data class OpenAiAudioConfig(
    val input: OpenAiAudioInputConfig,
    val output: OpenAiAudioOutputConfig,
)

@Serializable
internal data class OpenAiAudioInputConfig(
    val format: OpenAiAudioFormat,
    @SerialName("turn_detection")
    val turnDetection: OpenAiTurnDetection = OpenAiTurnDetection(),
)

@Serializable
internal data class OpenAiAudioOutputConfig(
    val format: OpenAiAudioFormat,
    val voice: String? = null,
)

@Serializable
internal data class OpenAiAudioFormat(
    val type: String = "audio/pcm",
    val rate: Int = AudioFormat.DEFAULT_SAMPLE_RATE_HZ,
)

@Serializable
internal data class OpenAiTurnDetection(
    val type: String = "server_vad",
)

@Serializable
internal data class OpenAiToolDefinition(
    val type: String = "function",
    val name: String,
    val description: String,
    val parameters: JsonObject,
)

@Serializable
internal data class OpenAiInputAudioBufferAppendEvent(
    val type: String = "input_audio_buffer.append",
    val audio: String,
)

@Serializable
internal data class OpenAiConversationItemCreateEvent(
    val type: String = "conversation.item.create",
    val item: OpenAiFunctionCallOutputItem,
)

@Serializable
internal data class OpenAiFunctionCallOutputItem(
    val type: String = "function_call_output",
    @SerialName("call_id")
    val callId: String,
    val output: String,
)

@Serializable
internal data class OpenAiResponseCreateEvent(
    val type: String = "response.create",
)

@Serializable
internal data class OpenAiResponseCancelEvent(
    val type: String = "response.cancel",
)

// --- Server -> Client payloads ---

@Serializable
internal data class OpenAiServerTypeEnvelope(
    val type: String,
)

@Serializable
internal data class OpenAiAudioDeltaPayload(
    val type: String = "",
    val delta: String = "",
    @SerialName("response_id")
    val responseId: String? = null,
    @SerialName("item_id")
    val itemId: String? = null,
)

@Serializable
internal data class OpenAiResponseDonePayload(
    val type: String = "",
    @SerialName("response_id")
    val responseId: String? = null,
    val response: OpenAiResponseBody? = null,
)

@Serializable
internal data class OpenAiResponseBody(
    val id: String? = null,
    val usage: OpenAiResponseUsage? = null,
)

@Serializable
internal data class OpenAiResponseUsage(
    @SerialName("input_tokens")
    val inputTokens: Long = 0L,
    @SerialName("output_tokens")
    val outputTokens: Long = 0L,
    @SerialName("input_token_details")
    val inputTokenDetails: OpenAiTokenDetails? = null,
    @SerialName("output_token_details")
    val outputTokenDetails: OpenAiTokenDetails? = null,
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
internal data class OpenAiTokenDetails(
    @SerialName("text_tokens")
    val textTokens: Long? = null,
    @SerialName("audio_tokens")
    val audioTokens: Long? = null,
)

@Serializable
internal data class OpenAiFunctionCallDonePayload(
    val type: String = "",
    @SerialName("call_id")
    val callId: String = "",
    val name: String = "",
    val arguments: String = "{}",
)

@Serializable
internal data class OpenAiTranscriptDonePayload(
    val type: String = "",
    val transcript: String = "",
    @SerialName("item_id")
    val itemId: String? = null,
    @SerialName("response_id")
    val responseId: String? = null,
)

@Serializable
internal data class OpenAiErrorPayload(
    val type: String = "",
    val error: OpenAiErrorDetail? = null,
)

@Serializable
internal data class OpenAiErrorDetail(
    val type: String? = null,
    val code: String? = null,
    val message: String? = null,
)

internal sealed interface OpenAiServerEvent {
    data class AudioDelta(
        val deltaBase64: String,
        val responseId: String? = null,
    ) : OpenAiServerEvent

    data class AudioDone(
        val responseId: String? = null,
    ) : OpenAiServerEvent

    data class ResponseDone(
        val usage: VoiceSessionEvent.UsageReported? = null,
    ) : OpenAiServerEvent

    data object SpeechStarted : OpenAiServerEvent

    data object SpeechStopped : OpenAiServerEvent

    data class FunctionCallDone(
        val callId: String,
        val name: String,
        val argumentsJson: String,
    ) : OpenAiServerEvent

    data class TranscriptCompleted(
        val role: TranscriptRole,
        val transcript: String,
    ) : OpenAiServerEvent

    data class Error(
        val message: String,
        val code: String? = null,
        val errorType: String? = null,
    ) : OpenAiServerEvent

    data class Unknown(
        val type: String,
    ) : OpenAiServerEvent
}

internal fun parseOpenAiServerEvent(rawJson: String): OpenAiServerEvent {
    val envelope = openAiJson.decodeFromString<OpenAiServerTypeEnvelope>(rawJson)
    return when (envelope.type) {
        "response.output_audio.delta",
        "response.audio.delta",
        -> {
            val payload = openAiJson.decodeFromString<OpenAiAudioDeltaPayload>(rawJson)
            OpenAiServerEvent.AudioDelta(
                deltaBase64 = payload.delta,
                responseId = payload.responseId,
            )
        }

        "response.output_audio.done",
        "response.audio.done",
        -> {
            val payload = openAiJson.decodeFromString<OpenAiResponseDonePayload>(rawJson)
            OpenAiServerEvent.AudioDone(responseId = payload.responseId)
        }

        "response.done" -> {
            val payload = openAiJson.decodeFromString<OpenAiResponseDonePayload>(rawJson)
            OpenAiServerEvent.ResponseDone(usage = payload.response?.usage?.toUsageReported())
        }
        "input_audio_buffer.speech_started" -> OpenAiServerEvent.SpeechStarted
        "input_audio_buffer.speech_stopped" -> OpenAiServerEvent.SpeechStopped

        "response.function_call_arguments.done" -> {
            val payload = openAiJson.decodeFromString<OpenAiFunctionCallDonePayload>(rawJson)
            OpenAiServerEvent.FunctionCallDone(
                callId = payload.callId,
                name = payload.name,
                argumentsJson = payload.arguments,
            )
        }

        "conversation.item.input_audio_transcription.completed" -> {
            val payload = openAiJson.decodeFromString<OpenAiTranscriptDonePayload>(rawJson)
            OpenAiServerEvent.TranscriptCompleted(
                role = TranscriptRole.USER,
                transcript = payload.transcript,
            )
        }

        "response.output_audio_transcript.done",
        "response.audio_transcript.done",
        -> {
            val payload = openAiJson.decodeFromString<OpenAiTranscriptDonePayload>(rawJson)
            OpenAiServerEvent.TranscriptCompleted(
                role = TranscriptRole.ASSISTANT,
                transcript = payload.transcript,
            )
        }

        "error" -> {
            val payload = openAiJson.decodeFromString<OpenAiErrorPayload>(rawJson)
            OpenAiServerEvent.Error(
                message = payload.error?.message ?: "Unknown OpenAI Realtime error",
                code = payload.error?.code,
                errorType = payload.error?.type,
            )
        }

        else -> OpenAiServerEvent.Unknown(type = envelope.type)
    }
}

internal fun VoiceSessionConfig.toOpenAiSessionUpdateEvent(): OpenAiSessionUpdateEvent {
    val format = audioFormat.toOpenAiAudioFormat()
    return OpenAiSessionUpdateEvent(
        session = OpenAiSessionConfig(
            type = "realtime",
            instructions = systemInstructions,
            audio = OpenAiAudioConfig(
                input = OpenAiAudioInputConfig(
                    format = format,
                    turnDetection = OpenAiTurnDetection(type = "server_vad"),
                ),
                output = OpenAiAudioOutputConfig(
                    format = format,
                    voice = voiceId?.takeIf { it.isNotBlank() },
                ),
            ),
            tools = tools.map { it.toOpenAiToolDefinition() },
            reasoning = reasoningEffort.toOpenAiReasoningConfig(),
        ),
    )
}

/**
 * OpenAI Realtime accepts `"minimal"`…`"xhigh"` and has no reasoning-off
 * value: explicit efforts pass through by wire name, while
 * [ReasoningEffort.NONE] and [ReasoningEffort.AUTO] omit the field so the
 * server default (`"low"`) applies.
 */
internal fun ReasoningEffort.toOpenAiReasoningConfig(): OpenAiReasoningConfig? = when (this) {
    ReasoningEffort.AUTO, ReasoningEffort.NONE -> null
    else -> OpenAiReasoningConfig(effort = wireName)
}

internal fun AudioFormat.toOpenAiAudioFormat(): OpenAiAudioFormat = when (encoding) {
    PcmEncoding.PCM_16BIT -> OpenAiAudioFormat(
        type = "audio/pcm",
        rate = sampleRateHz,
    )
}

internal fun ToolDefinition.toOpenAiToolDefinition(): OpenAiToolDefinition =
    OpenAiToolDefinition(
        type = "function",
        name = name,
        description = description,
        parameters = parameters,
    )
