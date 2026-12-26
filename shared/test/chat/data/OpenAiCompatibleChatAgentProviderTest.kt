package de.franzsw.ststutor.chat.data

import de.franzsw.ststutor.chat.domain.ChatHistoryMessage
import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.chat.domain.ChatMessageRole
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenAiCompatibleChatAgentProviderTest {

    @Test
    fun parsesFencedJsonAndRoutesToXaiEndpoint() = runTest {
        var capturedUrl = ""
        var capturedBody = ""

        val engine = MockEngine { request ->
            capturedUrl = request.url.toString()
            capturedBody = request.body.toByteArray().decodeToString()
            val content = """
                ```json
                {
                  "reply": "Nagyon jó! Mit csinálsz ma?",
                  "corrections": ["Use 'megyek' instead of 'menni' here."],
                  "savedVocabulary": [{"term": "megy", "explanation": "to go"}],
                  "practicedVocabulary": [{"term": "asztal", "contextNote": "used naturally"}]
                }
                ```
            """.trimIndent()
            val responseJson = """
                {"choices":[{"message":{"role":"assistant","content":${Json.encodeToString(kotlinx.serialization.serializer<String>(), content)}}}]}
            """.trimIndent()
            respond(
                content = responseJson,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val provider = OpenAiCompatibleChatAgentProvider(HttpClient(engine))
        val result = provider.generateTurn(
            providerId = "grok_voice",
            systemPrompt = "System instructions",
            history = listOf(ChatHistoryMessage(ChatMessageRole.USER, "Szia")),
            userMessage = "Én menni boltba",
            model = "grok-4.7",
            apiKey = "xai-key",
            reasoningEffort = ReasoningEffort.AUTO,
        )

        assertTrue(result.isSuccess)
        assertEquals("https://api.x.ai/v1/chat/completions", capturedUrl)
        val parsed = result.getOrThrow()
        assertEquals("Nagyon jó! Mit csinálsz ma?", parsed.reply)
        assertEquals(listOf("Use 'megyek' instead of 'menni' here."), parsed.corrections)
        assertEquals(1, parsed.savedVocabulary.size)
        assertEquals("megy", parsed.savedVocabulary.first().term)
        assertEquals(1, parsed.practicedVocabulary.size)

        val sentJson = Json.parseToJsonElement(capturedBody).jsonObject
        assertEquals(3, sentJson["messages"]?.jsonArray?.size)
        assertEquals("grok-4.7", sentJson["model"]?.jsonPrimitive?.content)
    }

    @Test
    fun malformedJsonReturnsFailure() = runTest {
        val engine = MockEngine {
            respond(
                content = """{"choices":[{"message":{"role":"assistant","content":"Not JSON at all"}}]}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val provider = OpenAiCompatibleChatAgentProvider(HttpClient(engine))
        val result = provider.generateTurn(
            providerId = "openai_realtime",
            systemPrompt = "System",
            history = emptyList(),
            userMessage = "Hello",
            model = "gpt-5.4-mini",
            apiKey = "sk-key",
            reasoningEffort = ReasoningEffort.AUTO,
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun routesOpenRouterAndParsesUsageTokensAndCost() = runTest {
        var capturedUrl = ""
        val engine = MockEngine { request ->
            capturedUrl = request.url.toString()
            respond(
                content = """
                    {
                      "choices": [
                        { "message": { "role": "assistant", "content": "{\"reply\":\"Szia!\",\"corrections\":[]}" } }
                      ],
                      "usage": {
                        "prompt_tokens": 300,
                        "completion_tokens": 45,
                        "cost": 0.0012
                      }
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val provider = OpenAiCompatibleChatAgentProvider(HttpClient(engine))
        val result = provider.generateTurn(
            providerId = "openrouter",
            systemPrompt = "System",
            history = emptyList(),
            userMessage = "Hello",
            model = "openai/gpt-5.4-mini",
            apiKey = "or-key",
            reasoningEffort = ReasoningEffort.AUTO,
        )
        assertTrue(result.isSuccess)
        assertEquals("https://openrouter.ai/api/v1/chat/completions", capturedUrl)
        val response = result.getOrThrow()
        assertEquals(300L, response.inputTokens)
        assertEquals(45L, response.outputTokens)
        assertEquals(0.0012, response.reportedCostUsd!!, 1e-9)
    }

    private fun capturingProvider(capturedBody: (String) -> Unit): OpenAiCompatibleChatAgentProvider {
        val engine = MockEngine { request ->
            capturedBody(request.body.toByteArray().decodeToString())
            respond(
                content = """{"choices":[{"message":{"role":"assistant","content":"{\"reply\":\"Szia!\",\"corrections\":[]}"}}]}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        return OpenAiCompatibleChatAgentProvider(HttpClient(engine))
    }

    private suspend fun capturePayload(
        providerId: String,
        model: String,
        reasoningEffort: ReasoningEffort,
    ): kotlinx.serialization.json.JsonObject {
        var body = ""
        val provider = capturingProvider { body = it }
        val result = provider.generateTurn(
            providerId = providerId,
            systemPrompt = "System",
            history = emptyList(),
            userMessage = "Hello",
            model = model,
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
        assertEquals(0.4, sent["temperature"]?.jsonPrimitive?.content?.toDoubleOrNull()!!, 1e-9)
    }

    @Test
    fun unsupportedEffortIsOmittedAndKeepsTemperature() = runTest {
        val sent = capturePayload("grok_voice", "grok-4.20-non-reasoning", ReasoningEffort.HIGH)

        assertFalse("reasoning_effort" in sent)
        assertFalse("reasoning" in sent)
        assertEquals(0.4, sent["temperature"]?.jsonPrimitive?.content?.toDoubleOrNull()!!, 1e-9)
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

    @Test
    fun openRouterAutoEffortOmitsReasoningAndKeepsTemperature() = runTest {
        val sent = capturePayload("openrouter", "openai/gpt-5.4-mini", ReasoningEffort.AUTO)

        assertFalse("reasoning" in sent)
        assertFalse("reasoning_effort" in sent)
        assertEquals(0.4, sent["temperature"]?.jsonPrimitive?.content?.toDoubleOrNull()!!, 1e-9)
    }
}
