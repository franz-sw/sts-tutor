package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.AudioFormat
import de.franzsw.ststutor.livetutor.domain.PcmEncoding
import de.franzsw.ststutor.livetutor.domain.ToolDefinition
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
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

    data object ResponseDone : GrokServerEvent

    data object SpeechStarted : GrokServerEvent

    data object SpeechStopped : GrokServerEvent

    data class FunctionCallDone(
        val callId: String,
        val name: String,
        val argumentsJson: String,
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

        "response.done" -> GrokServerEvent.ResponseDone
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
        ),
    )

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
