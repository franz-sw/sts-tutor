package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.livetutor.domain.TranscriptRole
import de.franzsw.ststutor.livetutor.domain.TranscriptTurn
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenAiCompatibleSessionSummarizerTest {

    private val sampleTranscript = listOf(
        TranscriptTurn(TranscriptRole.USER, "Hola, quiero practicar pedir comida."),
        TranscriptTurn(TranscriptRole.ASSISTANT, "¡Claro! ¿Qué te gustaría pedir hoy?"),
    )

    @Test
    fun grokSuccessParsesTopicAndSummary() = runTest {
        var capturedUrl = ""
        var capturedAuth = ""
        val client = HttpClient(
            MockEngine { request ->
                capturedUrl = request.url.toString()
                capturedAuth = request.headers[HttpHeaders.Authorization].orEmpty()
                respond(
                    content = """
                        {
                          "choices": [
                            {
                              "message": {
                                "role": "assistant",
                                "content": "{\"topic\":\"Pedir comida en un restaurante\",\"summary\":\"Practicamos frases básicas para pedir comida en español.\"}"
                              }
                            }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            },
        )
        val summarizer = OpenAiCompatibleSessionSummarizer(httpClient = client)

        val result = summarizer.summarize(
            transcript = sampleTranscript,
            targetLanguage = "Spanish",
            providerId = GrokVoiceProvider.PROVIDER_ID,
            modelName = "grok-4.7",
            apiKey = "xai-key-123",
            reasoningEffort = ReasoningEffort.AUTO,
        )

        assertTrue(result.isSuccess)
        assertEquals(OpenAiCompatibleSessionSummarizer.GROK_CHAT_COMPLETIONS_URL, capturedUrl)
        assertEquals("Bearer xai-key-123", capturedAuth)
        assertEquals("Pedir comida en un restaurante", result.getOrThrow().topic)
        assertEquals("Practicamos frases básicas para pedir comida en español.", result.getOrThrow().summary)
    }

    @Test
    fun openAiFencedJsonIsParsedCorrectly() = runTest {
        var capturedUrl = ""
        val client = HttpClient(
            MockEngine { request ->
                capturedUrl = request.url.toString()
                respond(
                    content = """
                        {
                          "choices": [
                            {
                              "message": {
                                "role": "assistant",
                                "content": "```json\n{\"topic\":\"Éttermi rendelés\",\"summary\":\"Gyakoroltuk az éttermi rendelést magyarul.\"}\n```"
                              }
                            }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            },
        )
        val summarizer = OpenAiCompatibleSessionSummarizer(httpClient = client)

        val result = summarizer.summarize(
            transcript = sampleTranscript,
            targetLanguage = "Hungarian",
            providerId = OpenAiVoiceProvider.PROVIDER_ID,
            modelName = "gpt-5.4-mini",
            apiKey = "sk-openai-123",
            reasoningEffort = ReasoningEffort.AUTO,
        )

        assertTrue(result.isSuccess)
        assertEquals(OpenAiCompatibleSessionSummarizer.OPENAI_CHAT_COMPLETIONS_URL, capturedUrl)
        assertEquals("Éttermi rendelés", result.getOrThrow().topic)
        assertEquals("Gyakoroltuk az éttermi rendelést magyarul.", result.getOrThrow().summary)
    }

    @Test
    fun auth401ReturnsFailure() = runTest {
        val client = HttpClient(
            MockEngine {
                respond(
                    content = """{"error":{"message":"Invalid API key"}}""",
                    status = HttpStatusCode.Unauthorized,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            },
        )
        val summarizer = OpenAiCompatibleSessionSummarizer(httpClient = client)

        val result = summarizer.summarize(
            transcript = sampleTranscript,
            targetLanguage = "Spanish",
            providerId = GrokVoiceProvider.PROVIDER_ID,
            modelName = "grok-4.7",
            apiKey = "bad-key",
            reasoningEffort = ReasoningEffort.AUTO,
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("401") == true)
    }

    @Test
    fun http500ReturnsFailure() = runTest {
        val client = HttpClient(
            MockEngine {
                respond(
                    content = "Internal Server Error",
                    status = HttpStatusCode.InternalServerError,
                )
            },
        )
        val summarizer = OpenAiCompatibleSessionSummarizer(httpClient = client)

        val result = summarizer.summarize(
            transcript = sampleTranscript,
            targetLanguage = "Spanish",
            providerId = OpenAiVoiceProvider.PROVIDER_ID,
            modelName = "gpt-5.4-mini",
            apiKey = "sk-test",
            reasoningEffort = ReasoningEffort.AUTO,
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("500") == true)
    }

    @Test
    fun malformedJsonReturnsFailure() = runTest {
        val client = HttpClient(
            MockEngine {
                respond(
                    content = """
                        {
                          "choices": [
                            {
                              "message": {
                                "role": "assistant",
                                "content": "This is not JSON at all"
                              }
                            }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            },
        )
        val summarizer = OpenAiCompatibleSessionSummarizer(httpClient = client)

        val result = summarizer.summarize(
            transcript = sampleTranscript,
            targetLanguage = "Spanish",
            providerId = GrokVoiceProvider.PROVIDER_ID,
            modelName = "grok-4.7",
            apiKey = "xai-key",
            reasoningEffort = ReasoningEffort.AUTO,
        )

        assertTrue(result.isFailure)
    }

    @Test
    fun buildSystemPromptUsesCustomInstructionsAndAppendsLanguageAndJsonFormat() {
        val summarizer = OpenAiCompatibleSessionSummarizer(
            httpClient = HttpClient(MockEngine { respond(content = "", status = HttpStatusCode.OK) }),
        )

        val prompt = summarizer.buildSystemPrompt(
            targetLanguage = "Hungarian",
            summarizationSystemPrompt = "Always mention mistakes made.",
        )

        assertTrue(prompt.contains("Always mention mistakes made."))
        assertTrue(prompt.contains("strictly in Hungarian"))
        assertTrue(prompt.contains("{\"topic\":\"...\",\"summary\":\"...\"}"))
    }

    @Test
    fun buildSystemPromptFallsBackToDefaultWhenCustomPromptIsBlank() {
        val summarizer = OpenAiCompatibleSessionSummarizer(
            httpClient = HttpClient(MockEngine { respond(content = "", status = HttpStatusCode.OK) }),
        )

        val prompt = summarizer.buildSystemPrompt(targetLanguage = "Spanish", summarizationSystemPrompt = "  ")

        assertTrue(prompt.contains("You summarize language tutoring sessions."))
        assertTrue(prompt.contains("strictly in Spanish"))
    }

    @Test
    fun emptyTranscriptReturnsFailureWithoutNetworkCall() = runTest {
        var called = false
        val client = HttpClient(
            MockEngine {
                called = true
                respond(content = "", status = HttpStatusCode.OK)
            },
        )
        val summarizer = OpenAiCompatibleSessionSummarizer(httpClient = client)

        val result = summarizer.summarize(
            transcript = emptyList(),
            targetLanguage = "Spanish",
            providerId = GrokVoiceProvider.PROVIDER_ID,
            modelName = "grok-4.7",
            apiKey = "xai-key",
            reasoningEffort = ReasoningEffort.AUTO,
        )

        assertTrue(result.isFailure)
        assertEquals(false, called)
    }

    @Test
    fun openRouterRoutesToOpenRouterEndpointParsesUsageAndRecordsSummarizationStats() = runTest {
        var capturedUrl = ""
        val recorded = mutableListOf<Triple<de.franzsw.ststutor.core.usage.domain.UsageCategory, String, de.franzsw.ststutor.core.usage.domain.UsageMetrics>>()
        val usageRepository = object : de.franzsw.ststutor.core.usage.domain.UsageRepository {
            override fun observeUsage() = kotlinx.coroutines.flow.emptyFlow<List<de.franzsw.ststutor.core.usage.domain.CategoryModelUsage>>()
            override suspend fun recordUsage(
                category: de.franzsw.ststutor.core.usage.domain.UsageCategory,
                modelName: String,
                metrics: de.franzsw.ststutor.core.usage.domain.UsageMetrics,
            ) {
                recorded += Triple(category, modelName, metrics)
            }
        }
        val engine = MockEngine { request ->
            capturedUrl = request.url.toString()
            respond(
                content = """
                    {
                      "choices": [
                        { "message": { "role": "assistant", "content": "{\"topic\":\"Cafe\",\"summary\":\"Ordered coffee.\"}" } }
                      ],
                      "usage": {
                        "prompt_tokens": 500,
                        "completion_tokens": 120,
                        "cost": 0.0021
                      }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val summarizer = OpenAiCompatibleSessionSummarizer(
            httpClient = HttpClient(engine),
            usageRepository = usageRepository,
        )

        val result = summarizer.summarize(
            transcript = listOf(TranscriptTurn(role = TranscriptRole.USER, text = "Hola")),
            targetLanguage = "es",
            providerId = "openrouter",
            modelName = "openai/gpt-5.4-mini",
            apiKey = "or-key",
            reasoningEffort = ReasoningEffort.AUTO,
        )

        assertTrue(result.isSuccess)
        assertEquals(OpenAiCompatibleSessionSummarizer.OPENROUTER_CHAT_COMPLETIONS_URL, capturedUrl)
        val usage = result.getOrThrow().usage!!
        assertEquals(500L, usage.inputTokens)
        assertEquals(120L, usage.outputTokens)
        assertEquals(0.0021, usage.costUsd, 1e-9)
        assertEquals(1, recorded.size)
        assertEquals(de.franzsw.ststutor.core.usage.domain.UsageCategory.SUMMARIZATION, recorded.single().first)
        assertEquals("openai/gpt-5.4-mini", recorded.single().second)
    }

    private suspend fun capturePayload(
        providerId: String,
        modelName: String,
        reasoningEffort: ReasoningEffort,
    ): kotlinx.serialization.json.JsonObject {
        var body = ""
        val engine = MockEngine { request ->
            body = request.body.toByteArray().decodeToString()
            respond(
                content = """{"choices":[{"message":{"role":"assistant","content":"{\"topic\":\"Cafe\",\"summary\":\"Ordered coffee.\"}"}}]}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val summarizer = OpenAiCompatibleSessionSummarizer(httpClient = HttpClient(engine))
        val result = summarizer.summarize(
            transcript = sampleTranscript,
            targetLanguage = "es",
            providerId = providerId,
            modelName = modelName,
            apiKey = "test-key",
            reasoningEffort = reasoningEffort,
        )
        assertTrue(result.isSuccess)
        return Json.parseToJsonElement(body).jsonObject
    }

    @Test
    fun explicitEffortSendsReasoningEffortAndOmitsTemperature() = runTest {
        val sent = capturePayload("openai_realtime", "gpt-5.4", ReasoningEffort.LOW)

        assertEquals("low", sent["reasoning_effort"]?.jsonPrimitive?.content)
        assertFalse("temperature" in sent)
        assertFalse("reasoning" in sent)
    }

    @Test
    fun autoEffortOmitsReasoningFieldAndKeepsTemperature() = runTest {
        val sent = capturePayload("grok_voice", "grok-4.7", ReasoningEffort.AUTO)

        assertFalse("reasoning_effort" in sent)
        assertFalse("reasoning" in sent)
        assertEquals(0.3, sent["temperature"]?.jsonPrimitive?.content?.toDoubleOrNull()!!, 1e-9)
    }

    @Test
    fun unsupportedEffortIsOmittedAndSummaryStillGenerated() = runTest {
        val sent = capturePayload("grok_voice", "grok-4.20-non-reasoning", ReasoningEffort.HIGH)

        assertFalse("reasoning_effort" in sent)
        assertFalse("reasoning" in sent)
        assertEquals(0.3, sent["temperature"]?.jsonPrimitive?.content?.toDoubleOrNull()!!, 1e-9)
    }

    @Test
    fun openRouterExplicitEffortSendsReasoningObjectAndOmitsTemperature() = runTest {
        val sent = capturePayload("openrouter", "openai/gpt-5.4-mini", ReasoningEffort.MEDIUM)

        val reasoning = sent["reasoning"]?.jsonObject
        assertEquals("medium", reasoning?.get("effort")?.jsonPrimitive?.content)
        assertEquals(true, reasoning?.get("exclude")?.jsonPrimitive?.content?.toBooleanStrictOrNull())
        assertFalse("reasoning_effort" in sent)
        assertFalse("temperature" in sent)
    }
}
