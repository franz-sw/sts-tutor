package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.livetutor.domain.AudioFormat
import de.franzsw.ststutor.livetutor.domain.ToolDefinition
import de.franzsw.ststutor.livetutor.domain.TranscriptRole
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class GrokRealtimeProtocolTest {

    @Test
    fun serializesSessionUpdateWithInstructionsPcm16ServerVadAndTools() {
        val toolSchema: JsonObject = buildJsonObject {
            put("type", "object")
            putJsonObject("properties") {
                putJsonObject("word") {
                    put("type", "string")
                }
            }
        }
        val config = VoiceSessionConfig(
            modelName = "grok-voice-3.0",
            apiKey = "xai-test-key",
            systemInstructions = "You are a Spanish tutor at B1 level.",
            voiceId = "ara",
            audioFormat = AudioFormat(),
            tools = listOf(
                ToolDefinition(
                    name = "save_vocabulary",
                    description = "Save an unknown word",
                    parameters = toolSchema,
                ),
            ),
        )

        val encoded = grokJson.encodeToString(config.toGrokSessionUpdateEvent())
        val json = grokJson.parseToJsonElement(encoded).jsonObject

        assertEquals("session.update", json["type"]?.jsonPrimitive?.content)
        val session = json["session"]!!.jsonObject
        assertEquals("You are a Spanish tutor at B1 level.", session["instructions"]?.jsonPrimitive?.content)
        assertEquals("ara", session["voice"]?.jsonPrimitive?.content)
        assertEquals("pcm16", session["input_audio_format"]?.jsonPrimitive?.content)
        assertEquals("pcm16", session["output_audio_format"]?.jsonPrimitive?.content)
        assertEquals("server_vad", session["turn_detection"]?.jsonObject?.get("type")?.jsonPrimitive?.content)

        val tools = session["tools"]!!.jsonArray
        assertEquals(1, tools.size)
        val firstTool = tools[0].jsonObject
        assertEquals("function", firstTool["type"]?.jsonPrimitive?.content)
        assertEquals("save_vocabulary", firstTool["name"]?.jsonPrimitive?.content)
        assertEquals("Save an unknown word", firstTool["description"]?.jsonPrimitive?.content)
        assertEquals(toolSchema, firstTool["parameters"]?.jsonObject)
    }

    @Test
    fun serializesLanguageHintForBareCodesAndOmitsWhenBlank() {
        // Bare Spanish must expand to a regional variant xAI accepts.
        val spanish = grokJson.encodeToString(
            VoiceSessionConfig(
                modelName = "grok-voice-3.0",
                apiKey = "xai-test-key",
                systemInstructions = "Tutor",
                language = "es",
            ).toGrokSessionUpdateEvent(),
        )
        val spanishSession = grokJson.parseToJsonElement(spanish).jsonObject["session"]!!.jsonObject
        val spanishHint = spanishSession["audio"]!!.jsonObject["input"]!!.jsonObject["transcription"]!!
            .jsonObject["language_hint"]!!.jsonPrimitive.content
        assertEquals("es-ES", spanishHint)

        // Bare German passes through as-is.
        val german = grokJson.encodeToString(
            VoiceSessionConfig(
                modelName = "grok-voice-3.0",
                apiKey = "xai-test-key",
                systemInstructions = "Tutor",
                language = "de",
            ).toGrokSessionUpdateEvent(),
        )
        val germanSession = grokJson.parseToJsonElement(german).jsonObject["session"]!!.jsonObject
        val germanHint = germanSession["audio"]!!.jsonObject["input"]!!.jsonObject["transcription"]!!
            .jsonObject["language_hint"]!!.jsonPrimitive.content
        assertEquals("de", germanHint)

        // Explicit regional variant is preserved and case-normalized.
        val brazilian = grokJson.encodeToString(
            VoiceSessionConfig(
                modelName = "grok-voice-3.0",
                apiKey = "xai-test-key",
                systemInstructions = "Tutor",
                language = "pt_br",
            ).toGrokSessionUpdateEvent(),
        )
        val brazilianSession = grokJson.parseToJsonElement(brazilian).jsonObject["session"]!!.jsonObject
        val brazilianHint = brazilianSession["audio"]!!.jsonObject["input"]!!.jsonObject["transcription"]!!
            .jsonObject["language_hint"]!!.jsonPrimitive.content
        assertEquals("pt-BR", brazilianHint)

        // Blank language omits the audio object entirely (server auto-detects).
        val blank = grokJson.encodeToString(
            VoiceSessionConfig(
                modelName = "grok-voice-3.0",
                apiKey = "xai-test-key",
                systemInstructions = "Tutor",
                language = "   ",
            ).toGrokSessionUpdateEvent(),
        )
        val blankSession = grokJson.parseToJsonElement(blank).jsonObject["session"]!!.jsonObject
        assertFalse(blankSession.containsKey("audio"))

        // Null language also omits.
        val nullLang = grokJson.encodeToString(
            VoiceSessionConfig(
                modelName = "grok-voice-3.0",
                apiKey = "xai-test-key",
                systemInstructions = "Tutor",
            ).toGrokSessionUpdateEvent(),
        )
        assertFalse(grokJson.parseToJsonElement(nullLang).jsonObject["session"]!!.jsonObject.containsKey("audio"))
    }

    @Test
    fun toGrokLanguageHintNormalizesCodesAndNames() {
        assertEquals("es-ES", "es".toGrokLanguageHint())
        assertEquals("es-ES", "ES".toGrokLanguageHint())
        assertEquals("es-ES", "Spanish".toGrokLanguageHint())
        assertEquals("es-MX", "es-mx".toGrokLanguageHint())
        assertEquals("pt-PT", "pt".toGrokLanguageHint())
        assertEquals("pt-BR", "PT-br".toGrokLanguageHint())
        assertEquals("ar-EG", "ar".toGrokLanguageHint())
        assertEquals("de", "DE".toGrokLanguageHint())
        assertEquals("de", "German".toGrokLanguageHint())
        assertEquals("hu", "hu".toGrokLanguageHint())
        assertEquals("ja", "ja".toGrokLanguageHint())
        assertEquals(null, null.toGrokLanguageHint())
        assertEquals(null, "   ".toGrokLanguageHint())
        assertEquals(null, "Not A Language At All".toGrokLanguageHint())
    }

    @Test
    fun omitsVoiceFieldWhenVoiceIdIsNullOrBlank() {
        val config = VoiceSessionConfig(
            modelName = "grok-voice-3.0",
            apiKey = "xai-test-key",
            systemInstructions = "Tutor",
            voiceId = "   ",
        )

        val encoded = grokJson.encodeToString(config.toGrokSessionUpdateEvent())
        val session = grokJson.parseToJsonElement(encoded).jsonObject["session"]!!.jsonObject

        assertFalse(session.containsKey("voice"))
    }

    @Test
    fun mapsReasoningEffortOntoGrokBinaryScale() {
        fun sessionFor(effort: ReasoningEffort) = grokJson.parseToJsonElement(
            grokJson.encodeToString(
                VoiceSessionConfig(
                    modelName = "grok-voice-3.0",
                    apiKey = "xai-test-key",
                    systemInstructions = "Tutor",
                    reasoningEffort = effort,
                ).toGrokSessionUpdateEvent(),
            ),
        ).jsonObject["session"]!!.jsonObject

        // Auto (and the default) omits the field so the server default applies.
        assertFalse(sessionFor(ReasoningEffort.AUTO).containsKey("reasoning"))
        val defaultSession = grokJson.parseToJsonElement(
            grokJson.encodeToString(
                VoiceSessionConfig(
                    modelName = "grok-voice-3.0",
                    apiKey = "xai-test-key",
                    systemInstructions = "Tutor",
                ).toGrokSessionUpdateEvent(),
            ),
        ).jsonObject["session"]!!.jsonObject
        assertFalse(defaultSession.containsKey("reasoning"))

        // None disables reasoning on Grok's binary scale.
        assertEquals(
            "none",
            sessionFor(ReasoningEffort.NONE)["reasoning"]?.jsonObject?.get("effort")?.jsonPrimitive?.content,
        )

        // Every other explicit effort enables high reasoning.
        listOf(
            ReasoningEffort.MINIMAL,
            ReasoningEffort.LOW,
            ReasoningEffort.MEDIUM,
            ReasoningEffort.HIGH,
            ReasoningEffort.XHIGH,
        ).forEach { effort ->
            assertEquals(
                "high",
                sessionFor(effort)["reasoning"]?.jsonObject?.get("effort")?.jsonPrimitive?.content,
                "expected $effort to map to high",
            )
        }
    }

    @Test
    fun serializesInputAudioBufferAppend() {
        val event = GrokInputAudioBufferAppendEvent(audio = "AQIDBA==")
        val json = grokJson.parseToJsonElement(grokJson.encodeToString(event)).jsonObject

        assertEquals("input_audio_buffer.append", json["type"]?.jsonPrimitive?.content)
        assertEquals("AQIDBA==", json["audio"]?.jsonPrimitive?.content)
    }

    @Test
    fun serializesFunctionCallOutputAndResponseCreate() {
        val itemCreate = GrokConversationItemCreateEvent(
            item = GrokFunctionCallOutputItem(
                callId = "call_123",
                output = """{"saved":true}""",
            ),
        )
        val itemJson = grokJson.parseToJsonElement(grokJson.encodeToString(itemCreate)).jsonObject
        assertEquals("conversation.item.create", itemJson["type"]?.jsonPrimitive?.content)
        val item = itemJson["item"]!!.jsonObject
        assertEquals("function_call_output", item["type"]?.jsonPrimitive?.content)
        assertEquals("call_123", item["call_id"]?.jsonPrimitive?.content)
        assertEquals("""{"saved":true}""", item["output"]?.jsonPrimitive?.content)

        val responseCreate = GrokResponseCreateEvent()
        val responseJson = grokJson.parseToJsonElement(grokJson.encodeToString(responseCreate)).jsonObject
        assertEquals("response.create", responseJson["type"]?.jsonPrimitive?.content)

        val responseCancel = GrokResponseCancelEvent()
        val cancelJson = grokJson.parseToJsonElement(grokJson.encodeToString(responseCancel)).jsonObject
        assertEquals("response.cancel", cancelJson["type"]?.jsonPrimitive?.content)
    }

    @Test
    fun parsesAudioDeltaAndAliasEvents() {
        val outputAudioDelta = """{"type":"response.output_audio.delta","delta":"AAAA","response_id":"resp_1","extra_field":42}"""
        val parsed1 = assertIs<GrokServerEvent.AudioDelta>(parseGrokServerEvent(outputAudioDelta))
        assertEquals("AAAA", parsed1.deltaBase64)
        assertEquals("resp_1", parsed1.responseId)

        val audioDeltaAlias = """{"type":"response.audio.delta","delta":"BBBB"}"""
        val parsed2 = assertIs<GrokServerEvent.AudioDelta>(parseGrokServerEvent(audioDeltaAlias))
        assertEquals("BBBB", parsed2.deltaBase64)

        assertIs<GrokServerEvent.AudioDone>(parseGrokServerEvent("""{"type":"response.output_audio.done"}"""))
        assertIs<GrokServerEvent.AudioDone>(parseGrokServerEvent("""{"type":"response.audio.done"}"""))
        assertIs<GrokServerEvent.ResponseDone>(parseGrokServerEvent("""{"type":"response.done"}"""))
    }

    @Test
    fun parsesSpeechAndFunctionCallAndErrorEvents() {
        assertIs<GrokServerEvent.SpeechStarted>(
            parseGrokServerEvent("""{"type":"input_audio_buffer.speech_started","audio_start_ms":120}"""),
        )
        assertIs<GrokServerEvent.SpeechStopped>(
            parseGrokServerEvent("""{"type":"input_audio_buffer.speech_stopped","audio_end_ms":950}"""),
        )

        val fnCall = assertIs<GrokServerEvent.FunctionCallDone>(
            parseGrokServerEvent(
                """{"type":"response.function_call_arguments.done","call_id":"call_42","name":"show_minor_error","arguments":"{\"wrong\":\"yo soy\"}"}""",
            ),
        )
        assertEquals("call_42", fnCall.callId)
        assertEquals("show_minor_error", fnCall.name)
        assertEquals("""{"wrong":"yo soy"}""", fnCall.argumentsJson)

        val errorEvent = assertIs<GrokServerEvent.Error>(
            parseGrokServerEvent("""{"type":"error","error":{"type":"invalid_request_error","code":"invalid_api_key","message":"Bad key"}}"""),
        )
        assertEquals("Bad key", errorEvent.message)
        assertEquals("invalid_api_key", errorEvent.code)
        assertEquals("invalid_request_error", errorEvent.errorType)

        val unknown = assertIs<GrokServerEvent.Unknown>(
            parseGrokServerEvent("""{"type":"session.updated","event_id":"evt_1"}"""),
        )
        assertEquals("session.updated", unknown.type)
    }

    @Test
    fun parsesUserAndAssistantTranscriptEvents() {
        val userTranscript = assertIs<GrokServerEvent.TranscriptCompleted>(
            parseGrokServerEvent(
                """{"type":"conversation.item.input_audio_transcription.completed","item_id":"item_1","transcript":"Szia, hogy vagy?"}""",
            ),
        )
        assertEquals(TranscriptRole.USER, userTranscript.role)
        assertEquals("Szia, hogy vagy?", userTranscript.transcript)

        val assistantOutputTranscript = assertIs<GrokServerEvent.TranscriptCompleted>(
            parseGrokServerEvent(
                """{"type":"response.output_audio_transcript.done","response_id":"resp_1","transcript":"Jól vagyok, köszönöm!"}""",
            ),
        )
        assertEquals(TranscriptRole.ASSISTANT, assistantOutputTranscript.role)
        assertEquals("Jól vagyok, köszönöm!", assistantOutputTranscript.transcript)

        val assistantAliasTranscript = assertIs<GrokServerEvent.TranscriptCompleted>(
            parseGrokServerEvent(
                """{"type":"response.audio_transcript.done","response_id":"resp_2","transcript":"Miről beszélgessünk?"}""",
            ),
        )
        assertEquals(TranscriptRole.ASSISTANT, assistantAliasTranscript.role)
        assertEquals("Miről beszélgessünk?", assistantAliasTranscript.transcript)
    }

    @Test
    fun parsesResponseDoneUsageAndIgnoresMissingUsage() {
        val withUsage = assertIs<GrokServerEvent.ResponseDone>(
            parseGrokServerEvent(
                """
                {
                  "type": "response.done",
                  "response": {
                    "id": "resp_1",
                    "usage": {
                      "input_tokens": 120,
                      "output_tokens": 80
                    }
                  }
                }
                """.trimIndent(),
            ),
        )
        val usage = withUsage.usage!!
        assertEquals(120L, usage.inputTokens)
        assertEquals(80L, usage.outputTokens)
        assertEquals(0L, usage.audioInputTokens)
        assertEquals(0L, usage.audioOutputTokens)

        val withoutUsage = assertIs<GrokServerEvent.ResponseDone>(
            parseGrokServerEvent("""{"type":"response.done"}"""),
        )
        kotlin.test.assertNull(withoutUsage.usage)
    }
}
