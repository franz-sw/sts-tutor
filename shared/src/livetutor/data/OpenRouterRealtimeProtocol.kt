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
internal val openRouterJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

@Serializable
internal data class OpenRouterSessionUpdateEvent(
    val type: String = "session.update",
    val session: OpenRouterSessionConfig,
)

@Serializable
internal data class OpenRouterSessionConfig(
    val type: String = "realtime",
    val instructions: String,
    val audio: OpenRouterAudioConfig,
    val tools: List<OpenRouterToolDefinition> = emptyList(),
    val reasoning: OpenRouterReasoningConfig? = null,
)

@Serializable
internal data class OpenRouterReasoningConfig(
    val effort: String,
)

@Serializable
internal data class OpenRouterAudioConfig(
    val input: OpenRouterAudioInputConfig,
    val output: OpenRouterAudioOutputConfig,
)

@Serializable
internal data class OpenRouterAudioInputConfig(
    val format: OpenRouterAudioFormat,
    val transcription: OpenRouterInputAudioTranscription = OpenRouterInputAudioTranscription(),
    @SerialName("turn_detection")
    val turnDetection: OpenRouterTurnDetection = OpenRouterTurnDetection(),
)

@Serializable
internal data class OpenRouterInputAudioTranscription(
    val model: String? = null,
)

@Serializable
internal data class OpenRouterAudioOutputConfig(
    val format: OpenRouterAudioFormat,
    val voice: String? = null,
)

@Serializable
internal data class OpenRouterAudioFormat(
    val type: String = "audio/pcm",
    val rate: Int = AudioFormat.DEFAULT_SAMPLE_RATE_HZ,
)

@Serializable
internal data class OpenRouterTurnDetection(
    val type: String = "server_vad",
)

@Serializable
internal data class OpenRouterToolDefinition(
    val type: String = "function",
    val name: String,
    val description: String,
    val parameters: JsonObject,
)

@Serializable
internal data class OpenRouterInputAudioBufferAppendEvent(
    val type: String = "input_audio_buffer.append",
    val audio: String,
)

@Serializable
internal data class OpenRouterConversationItemCreateEvent(
    val type: String = "conversation.item.create",
    val item: OpenRouterFunctionCallOutputItem,
)

@Serializable
internal data class OpenRouterFunctionCallOutputItem(
    val type: String = "function_call_output",
    @SerialName("call_id")
    val callId: String,
    val output: String,
)

@Serializable
internal data class OpenRouterResponseCreateEvent(
    val type: String = "response.create",
)

@Serializable
internal data class OpenRouterResponseCancelEvent(
    val type: String = "response.cancel",
)

internal fun buildOpenRouterSessionUpdateEvent(config: VoiceSessionConfig): OpenRouterSessionUpdateEvent {
    require(config.audioFormat.encoding == PcmEncoding.PCM_16BIT) {
        "OpenRouter Realtime requires PCM_16BIT audio encoding"
    }
    val audioFormat = OpenRouterAudioFormat(
        type = "audio/pcm",
        rate = config.audioFormat.sampleRateHz,
    )
    val transcription = if (config.modelName.startsWith("openai/gpt-realtime")) {
        OpenRouterInputAudioTranscription(model = "gpt-transcribe")
    } else {
        OpenRouterInputAudioTranscription(model = null)
    }
    return OpenRouterSessionUpdateEvent(
        session = OpenRouterSessionConfig(
            instructions = config.systemInstructions,
            audio = OpenRouterAudioConfig(
                input = OpenRouterAudioInputConfig(
                    format = audioFormat,
                    transcription = transcription,
                ),
                output = OpenRouterAudioOutputConfig(
                    format = audioFormat,
                    voice = config.voiceId?.takeIf { it.isNotBlank() },
                ),
            ),
            tools = config.tools.map { it.toOpenRouterTool() },
            reasoning = config.reasoningEffort.toOpenRouterReasoningConfig(),
        ),
    )
}

/**
 * OpenRouter Realtime only accepts the `"low"`/`"medium"`/`"high"` scale and
 * rejects `"minimal"` verbatim, so efforts are clamped onto that scale:
 * [ReasoningEffort.MINIMAL] clamps up to `"low"`, `High`/`XHigh` cap at
 * `"high"`, and [ReasoningEffort.NONE] (no reasoning-off value exists on this
 * scale) plus [ReasoningEffort.AUTO] omit the field so the server default
 * applies. Off-scale values are never sent verbatim.
 */
internal fun ReasoningEffort.toOpenRouterReasoningConfig(): OpenRouterReasoningConfig? = when (this) {
    ReasoningEffort.AUTO, ReasoningEffort.NONE -> null
    ReasoningEffort.MINIMAL, ReasoningEffort.LOW -> OpenRouterReasoningConfig(effort = "low")
    ReasoningEffort.MEDIUM -> OpenRouterReasoningConfig(effort = "medium")
    ReasoningEffort.HIGH, ReasoningEffort.XHIGH -> OpenRouterReasoningConfig(effort = "high")
}

private fun ToolDefinition.toOpenRouterTool(): OpenRouterToolDefinition = OpenRouterToolDefinition(
    name = name,
    description = description,
    parameters = parameters,
)

@Serializable
private data class OpenRouterServerTypeEnvelope(
    val type: String = "",
)

@Serializable
internal data class OpenRouterAudioDeltaPayload(
    val type: String = "",
    val delta: String = "",
    @SerialName("response_id")
    val responseId: String? = null,
)

@Serializable
internal data class OpenRouterResponseDonePayload(
    val type: String = "",
    @SerialName("response_id")
    val responseId: String? = null,
    val response: OpenAiResponseBody? = null,
)

@Serializable
internal data class OpenRouterFunctionCallDonePayload(
    val type: String = "",
    @SerialName("call_id")
    val callId: String = "",
    val name: String = "",
    val arguments: String = "{}",
)

@Serializable
internal data class OpenRouterTranscriptDonePayload(
    val type: String = "",
    val transcript: String = "",
)

@Serializable
internal data class OpenRouterErrorPayload(
    val type: String = "",
    val error: OpenAiErrorDetail? = null,
)

internal sealed interface OpenRouterServerEvent {
    data class AudioDelta(
        val deltaBase64: String,
        val responseId: String? = null,
    ) : OpenRouterServerEvent

    data class AudioDone(
        val responseId: String? = null,
    ) : OpenRouterServerEvent

    data class ResponseDone(
        val usage: VoiceSessionEvent.UsageReported? = null,
    ) : OpenRouterServerEvent

    data object SpeechStarted : OpenRouterServerEvent

    data object SpeechStopped : OpenRouterServerEvent

    data class FunctionCallDone(
        val callId: String,
        val name: String,
        val argumentsJson: String,
    ) : OpenRouterServerEvent

    data class TranscriptCompleted(
        val role: TranscriptRole,
        val transcript: String,
    ) : OpenRouterServerEvent

    data class Error(
        val message: String,
        val code: String? = null,
        val errorType: String? = null,
    ) : OpenRouterServerEvent

    data class Unknown(
        val type: String,
    ) : OpenRouterServerEvent
}

internal fun parseOpenRouterServerEvent(rawJson: String): OpenRouterServerEvent {
    val envelope = openRouterJson.decodeFromString<OpenRouterServerTypeEnvelope>(rawJson)
    return when (envelope.type) {
        "response.output_audio.delta",
        "response.audio.delta",
        -> {
            val payload = openRouterJson.decodeFromString<OpenRouterAudioDeltaPayload>(rawJson)
            OpenRouterServerEvent.AudioDelta(
                deltaBase64 = payload.delta,
                responseId = payload.responseId,
            )
        }

        "response.output_audio.done",
        "response.audio.done",
        -> {
            val payload = openRouterJson.decodeFromString<OpenRouterResponseDonePayload>(rawJson)
            OpenRouterServerEvent.AudioDone(responseId = payload.responseId)
        }

        "response.done" -> {
            val payload = openRouterJson.decodeFromString<OpenRouterResponseDonePayload>(rawJson)
            OpenRouterServerEvent.ResponseDone(usage = payload.response?.usage?.toUsageReported())
        }

        "input_audio_buffer.speech_started" -> OpenRouterServerEvent.SpeechStarted
        "input_audio_buffer.speech_stopped" -> OpenRouterServerEvent.SpeechStopped

        "response.function_call_arguments.done" -> {
            val payload = openRouterJson.decodeFromString<OpenRouterFunctionCallDonePayload>(rawJson)
            OpenRouterServerEvent.FunctionCallDone(
                callId = payload.callId,
                name = payload.name,
                argumentsJson = payload.arguments,
            )
        }

        "conversation.item.input_audio_transcription.completed" -> {
            val payload = openRouterJson.decodeFromString<OpenRouterTranscriptDonePayload>(rawJson)
            OpenRouterServerEvent.TranscriptCompleted(
                role = TranscriptRole.USER,
                transcript = payload.transcript,
            )
        }

        "response.output_audio_transcript.done",
        "response.audio_transcript.done",
        -> {
            val payload = openRouterJson.decodeFromString<OpenRouterTranscriptDonePayload>(rawJson)
            OpenRouterServerEvent.TranscriptCompleted(
                role = TranscriptRole.ASSISTANT,
                transcript = payload.transcript,
            )
        }

        "error" -> {
            val payload = openRouterJson.decodeFromString<OpenRouterErrorPayload>(rawJson)
            OpenRouterServerEvent.Error(
                message = payload.error?.message ?: "Unknown OpenRouter Realtime error",
                code = payload.error?.code,
                errorType = payload.error?.type,
            )
        }

        else -> OpenRouterServerEvent.Unknown(type = envelope.type)
    }
}
