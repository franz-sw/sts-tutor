package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.livetutor.domain.AudioFormat
import de.franzsw.ststutor.livetutor.domain.ToolDefinition
import de.franzsw.ststutor.livetutor.domain.TranscriptRole
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class OpenAiRealtimeProtocolTest {

    @Test
    fun serializesGaSessionUpdateWithRealtimeTypeAudioFormatServerVadVoiceAndTools() {
        val toolSchema: JsonObject = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                putJsonObject("word") {
                    put("type", "string")
                }
            }
        }
        val config = VoiceSessionConfig(
            modelName = "gpt-realtime-2.1",
            apiKey = "sk-test-key",
            systemInstructions = "You are a Spanish tutor at B1 level.",
            voiceId = "marin",
            audioFormat = AudioFormat(),
            tools = listOf(
                ToolDefinition(
                    name = "save_vocabulary",
                    description = "Save an unknown word",
                    parameters = toolSchema,
                ),
            ),
        )

        val encoded = openAiJson.encodeToString(config.toOpenAiSessionUpdateEvent())
        val json = openAiJson.parseToJsonElement(encoded).jsonObject

        assertEquals("session.update", json["type"]?.jsonPrimitive?.content)
        val session = json["session"]!!.jsonObject
        assertEquals("realtime", session["type"]?.jsonPrimitive?.content)
        assertEquals("You are a Spanish tutor at B1 level.", session["instructions"]?.jsonPrimitive?.content)

        val audio = session["audio"]!!.jsonObject
        val input = audio["input"]!!.jsonObject
        assertEquals("audio/pcm", input["format"]!!.jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals(24000, input["format"]!!.jsonObject["rate"]?.jsonPrimitive?.int)
        assertEquals("server_vad", input["turn_detection"]!!.jsonObject["type"]?.jsonPrimitive?.content)

        val output = audio["output"]!!.jsonObject
        assertEquals("audio/pcm", output["format"]!!.jsonObject["type"]?.jsonPrimitive?.content)
        assertEquals(24000, output["format"]!!.jsonObject["rate"]?.jsonPrimitive?.int)
        assertEquals("marin", output["voice"]?.jsonPrimitive?.content)

        val transcription = session["input_audio_transcription"]!!.jsonObject
        assertEquals("gpt-4o-mini-transcribe", transcription["model"]?.jsonPrimitive?.content)

        val tools = session["tools"]!!.jsonArray
        assertEquals(1, tools.size)
        val firstTool = tools[0].jsonObject
        assertEquals("function", firstTool["type"]?.jsonPrimitive?.content)
        assertEquals("save_vocabulary", firstTool["name"]?.jsonPrimitive?.content)
        assertEquals("Save an unknown word", firstTool["description"]?.jsonPrimitive?.content)
        assertEquals(toolSchema, firstTool["parameters"]?.jsonObject)
    }

    @Test
    fun omitsVoiceFieldWhenVoiceIdIsNullOrBlank() {
        val config = VoiceSessionConfig(
            modelName = "gpt-realtime-2.1",
            apiKey = "sk-test-key",
            systemInstructions = "Tutor",
            voiceId = "   ",
        )

        val encoded = openAiJson.encodeToString(config.toOpenAiSessionUpdateEvent())
        val output = openAiJson.parseToJsonElement(encoded).jsonObject["session"]!!
            .jsonObject["audio"]!!.jsonObject["output"]!!.jsonObject

        assertFalse(output.containsKey("voice"))
    }

    @Test
    fun mapsReasoningEffortOntoOpenAiRealtimeScale() {
        fun sessionFor(effort: ReasoningEffort) = openAiJson.parseToJsonElement(
            openAiJson.encodeToString(
                VoiceSessionConfig(
                    modelName = "gpt-realtime-2.1",
                    apiKey = "sk-test-key",
                    systemInstructions = "Tutor",
                    reasoningEffort = effort,
                ).toOpenAiSessionUpdateEvent(),
            ),
        ).jsonObject["session"]!!.jsonObject

        // Auto (and the default) omits the field; None is also omitted
        // because OpenAI Realtime has no reasoning-off value.
        assertFalse(sessionFor(ReasoningEffort.AUTO).containsKey("reasoning"))
        assertFalse(sessionFor(ReasoningEffort.NONE).containsKey("reasoning"))
        val defaultSession = openAiJson.parseToJsonElement(
            openAiJson.encodeToString(
                VoiceSessionConfig(
                    modelName = "gpt-realtime-2.1",
                    apiKey = "sk-test-key",
                    systemInstructions = "Tutor",
                ).toOpenAiSessionUpdateEvent(),
            ),
        ).jsonObject["session"]!!.jsonObject
        assertFalse(defaultSession.containsKey("reasoning"))

        // Explicit efforts pass through by wire name.
        listOf(
            ReasoningEffort.MINIMAL to "minimal",
            ReasoningEffort.LOW to "low",
            ReasoningEffort.MEDIUM to "medium",
            ReasoningEffort.HIGH to "high",
            ReasoningEffort.XHIGH to "xhigh",
        ).forEach { (effort, wire) ->
            assertEquals(
                wire,
                sessionFor(effort)["reasoning"]?.jsonObject?.get("effort")?.jsonPrimitive?.content,
                "expected $effort to map to $wire",
            )
        }
    }

    @Test
    fun serializesInputAudioBufferAppend() {
        val event = OpenAiInputAudioBufferAppendEvent(audio = "AQIDBA==")
        val json = openAiJson.parseToJsonElement(openAiJson.encodeToString(event)).jsonObject

        assertEquals("input_audio_buffer.append", json["type"]?.jsonPrimitive?.content)
        assertEquals("AQIDBA==", json["audio"]?.jsonPrimitive?.content)
    }

    @Test
    fun serializesFunctionCallOutputResponseCreateAndResponseCancel() {
        val itemCreate = OpenAiConversationItemCreateEvent(
            item = OpenAiFunctionCallOutputItem(
                callId = "call_123",
                output = """{"saved":true}""",
            ),
        )
        val itemJson = openAiJson.parseToJsonElement(openAiJson.encodeToString(itemCreate)).jsonObject
        assertEquals("conversation.item.create", itemJson["type"]?.jsonPrimitive?.content)
        val item = itemJson["item"]!!.jsonObject
        assertEquals("function_call_output", item["type"]?.jsonPrimitive?.content)
        assertEquals("call_123", item["call_id"]?.jsonPrimitive?.content)
        assertEquals("""{"saved":true}""", item["output"]?.jsonPrimitive?.content)

        val responseCreate = OpenAiResponseCreateEvent()
        val responseJson = openAiJson.parseToJsonElement(openAiJson.encodeToString(responseCreate)).jsonObject
        assertEquals("response.create", responseJson["type"]?.jsonPrimitive?.content)

        val responseCancel = OpenAiResponseCancelEvent()
        val cancelJson = openAiJson.parseToJsonElement(openAiJson.encodeToString(responseCancel)).jsonObject
        assertEquals("response.cancel", cancelJson["type"]?.jsonPrimitive?.content)
    }

    @Test
    fun parsesAudioDeltaAndDoneEvents() {
        val outputAudioDelta = """{"type":"response.output_audio.delta","delta":"AAAA","response_id":"resp_1","extra_field":42}"""
        val parsed1 = assertIs<OpenAiServerEvent.AudioDelta>(parseOpenAiServerEvent(outputAudioDelta))
        assertEquals("AAAA", parsed1.deltaBase64)
        assertEquals("resp_1", parsed1.responseId)

        val audioDeltaAlias = """{"type":"response.audio.delta","delta":"BBBB"}"""
        val parsed2 = assertIs<OpenAiServerEvent.AudioDelta>(parseOpenAiServerEvent(audioDeltaAlias))
        assertEquals("BBBB", parsed2.deltaBase64)

        assertIs<OpenAiServerEvent.AudioDone>(parseOpenAiServerEvent("""{"type":"response.output_audio.done"}"""))
        assertIs<OpenAiServerEvent.AudioDone>(parseOpenAiServerEvent("""{"type":"response.audio.done"}"""))
        assertIs<OpenAiServerEvent.ResponseDone>(parseOpenAiServerEvent("""{"type":"response.done"}"""))
    }

    @Test
    fun parsesSpeechAndFunctionCallAndErrorEvents() {
        assertIs<OpenAiServerEvent.SpeechStarted>(
            parseOpenAiServerEvent("""{"type":"input_audio_buffer.speech_started","audio_start_ms":120}"""),
        )
        assertIs<OpenAiServerEvent.SpeechStopped>(
            parseOpenAiServerEvent("""{"type":"input_audio_buffer.speech_stopped","audio_end_ms":950}"""),
        )

        val fnCall = assertIs<OpenAiServerEvent.FunctionCallDone>(
            parseOpenAiServerEvent(
                """{"type":"response.function_call_arguments.done","call_id":"call_42","name":"show_minor_error","arguments":"{\"wrong\":\"yo soy\"}"}""",
            ),
        )
        assertEquals("call_42", fnCall.callId)
        assertEquals("show_minor_error", fnCall.name)
        assertEquals("""{"wrong":"yo soy"}""", fnCall.argumentsJson)

        val errorEvent = assertIs<OpenAiServerEvent.Error>(
            parseOpenAiServerEvent("""{"type":"error","error":{"type":"invalid_request_error","code":"invalid_api_key","message":"Incorrect API key provided"}}"""),
        )
        assertEquals("Incorrect API key provided", errorEvent.message)
        assertEquals("invalid_api_key", errorEvent.code)
        assertEquals("invalid_request_error", errorEvent.errorType)

        val unknown = assertIs<OpenAiServerEvent.Unknown>(
            parseOpenAiServerEvent("""{"type":"session.updated","event_id":"evt_1"}"""),
        )
        assertEquals("session.updated", unknown.type)
    }

    @Test
    fun parsesUserAndAssistantTranscriptEvents() {
        val userTranscript = assertIs<OpenAiServerEvent.TranscriptCompleted>(
            parseOpenAiServerEvent(
                """{"type":"conversation.item.input_audio_transcription.completed","item_id":"item_1","transcript":"Buenos días"}""",
            ),
        )
        assertEquals(TranscriptRole.USER, userTranscript.role)
        assertEquals("Buenos días", userTranscript.transcript)

        val assistantOutputTranscript = assertIs<OpenAiServerEvent.TranscriptCompleted>(
            parseOpenAiServerEvent(
                """{"type":"response.output_audio_transcript.done","response_id":"resp_1","transcript":"¡Buenos días!"}""",
            ),
        )
        assertEquals(TranscriptRole.ASSISTANT, assistantOutputTranscript.role)
        assertEquals("¡Buenos días!", assistantOutputTranscript.transcript)

        val assistantAliasTranscript = assertIs<OpenAiServerEvent.TranscriptCompleted>(
            parseOpenAiServerEvent(
                """{"type":"response.audio_transcript.done","response_id":"resp_2","transcript":"¿Qué tal?"}""",
            ),
        )
        assertEquals(TranscriptRole.ASSISTANT, assistantAliasTranscript.role)
        assertEquals("¿Qué tal?", assistantAliasTranscript.transcript)
    }

    @Test
    fun parsesResponseDoneUsageAndIgnoresMissingUsage() {
        val withUsage = assertIs<OpenAiServerEvent.ResponseDone>(
            parseOpenAiServerEvent(
                """
                {
                  "type": "response.done",
                  "response": {
                    "id": "resp_1",
                    "usage": {
                      "input_tokens": 200,
                      "output_tokens": 150,
                      "input_token_details": {"text_tokens": 50, "audio_tokens": 150},
                      "output_token_details": {"text_tokens": 40, "audio_tokens": 110},
                      "cost": 0.0042
                    }
                  }
                }
                """.trimIndent(),
            ),
        )
        val usage = withUsage.usage!!
        assertEquals(50L, usage.inputTokens)
        assertEquals(40L, usage.outputTokens)
        assertEquals(150L, usage.audioInputTokens)
        assertEquals(110L, usage.audioOutputTokens)
        assertEquals(0.0042, usage.costUsd!!, 1e-9)

        val withoutUsage = assertIs<OpenAiServerEvent.ResponseDone>(
            parseOpenAiServerEvent("""{"type":"response.done","response":{"id":"resp_2"}}"""),
        )
        kotlin.test.assertNull(withoutUsage.usage)
    }
}
