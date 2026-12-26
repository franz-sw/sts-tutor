package de.franzsw.ststutor.core.pricing

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.settings.domain.ModelRole
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenRouterModelCatalogClientTest {

    @Test
    fun fetchesParsesPricingAndCachesModels() = runTest {
        var capturedUrl = ""
        val engine = MockEngine { request ->
            capturedUrl = request.url.toString()
            respond(
                content = """
                    {
                      "data": [
                        {
                          "id": "openai/gpt-4o-mini",
                          "name": "GPT-4o mini",
                          "pricing": {
                            "prompt": "0.00000015",
                            "completion": "0.0000006",
                            "request": "0"
                          }
                        },
                        {
                          "id": "openrouter/auto",
                          "name": "Auto Router",
                          "pricing": {
                            "prompt": "-1",
                            "completion": "-1"
                          }
                        }
                      ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val cache = InMemoryOpenRouterModelCache()
        val client = OpenRouterModelCatalogClient(HttpClient(engine), cache)

        val result = client.fetchModels(
            query = "gpt",
            outputModalities = "text",
            endpoints = "chat",
            limit = 25,
        )

        assertTrue(result.isSuccess)
        assertTrue(capturedUrl.contains("q=gpt"))
        assertTrue(capturedUrl.contains("output_modalities=text"))
        assertTrue(capturedUrl.contains("endpoints=chat"))
        assertTrue(capturedUrl.contains("limit=25"))

        val models = result.getOrThrow()
        assertEquals(2, models.size)
        assertEquals("openai/gpt-4o-mini", models[0].id)
        assertEquals(0.15, models[0].pricing.inputUsdPer1M!!, 1e-6)
        assertEquals(0.60, models[0].pricing.outputUsdPer1M!!, 1e-6)
        assertEquals(0.0, models[0].pricing.perRequestUsd!!, 1e-9)

        // Negative "-1" dynamic pricing is treated as null
        assertNull(models[1].pricing.inputUsdPer1M)
        assertNull(models[1].pricing.outputUsdPer1M)

        // Cached entries survive offline lookup
        val cachedPricing = client.getCachedPricing("openai/gpt-4o-mini")
        assertEquals(0.15, cachedPricing?.inputUsdPer1M!!, 1e-6)
        assertEquals(listOf("openai/gpt-4o-mini"), client.searchCached("4o").map { it.id })
    }

    @Test
    fun fetchesParsesReasoningSupportAndCachesItWithPricing() = runTest {
        val engine = MockEngine {
            respond(
                content = """
                    {
                      "data": [
                        {
                          "id": "openai/gpt-5.4",
                          "name": "GPT-5.4",
                          "pricing": { "prompt": "0.0000025", "completion": "0.000015" },
                          "reasoning": {
                            "mandatory": false,
                            "default_enabled": false,
                            "supported_efforts": ["xhigh", "high", "medium", "low", "none"],
                            "default_effort": "medium"
                          }
                        },
                        {
                          "id": "x-ai/grok-4.7",
                          "name": "Grok 4.7",
                          "reasoning": {
                            "mandatory": true,
                            "supported_efforts": ["xhigh", "high", "medium", "low", "none"],
                            "default_effort": "high"
                          }
                        },
                        {
                          "id": "openai/gpt-6-luna",
                          "name": "GPT-6 Luna",
                          "reasoning": {
                            "mandatory": false,
                            "supported_efforts": ["max", "xhigh", "high", "medium", "low", "none"],
                            "default_effort": "medium"
                          }
                        },
                        {
                          "id": "some/non-reasoning-model",
                          "name": "Plain Model"
                        }
                      ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val cache = InMemoryOpenRouterModelCache()
        val client = OpenRouterModelCatalogClient(HttpClient(engine), cache)

        val models = client.fetchModels().getOrThrow()
        assertEquals(4, models.size)

        val gpt54 = models.first { it.id == "openai/gpt-5.4" }
        assertEquals(listOf("xhigh", "high", "medium", "low", "none"), gpt54.reasoningSupportedEfforts)
        assertEquals("medium", gpt54.reasoningDefaultEffort)
        assertEquals(false, gpt54.reasoningMandatory)
        assertEquals(
            setOf(
                ReasoningEffort.NONE,
                ReasoningEffort.LOW,
                ReasoningEffort.MEDIUM,
                ReasoningEffort.HIGH,
                ReasoningEffort.XHIGH,
            ),
            gpt54.resolvedReasoningEfforts(),
        )

        // Mandatory reasoning excludes "none" from the offered efforts.
        val grok47 = models.first { it.id == "x-ai/grok-4.7" }
        assertEquals(true, grok47.reasoningMandatory)
        assertEquals(
            setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.XHIGH),
            grok47.resolvedReasoningEfforts(),
        )

        // Provider-only levels this app does not offer ("max") are dropped.
        val luna = models.first { it.id == "openai/gpt-6-luna" }
        assertTrue(ReasoningEffort.NONE in luna.resolvedReasoningEfforts())
        assertEquals(5, luna.resolvedReasoningEfforts().size)

        // Models without a reasoning block report no support.
        val plain = models.first { it.id == "some/non-reasoning-model" }
        assertTrue(plain.resolvedReasoningEfforts().isEmpty())
        assertEquals(false, plain.reasoningMandatory)
        assertEquals(null, plain.reasoningDefaultEffort)

        // Cached reasoning metadata survives offline lookup with pricing.
        val cached = client.searchCached("gpt-5.4").single()
        assertEquals(gpt54.resolvedReasoningEfforts(), cached.resolvedReasoningEfforts())
        assertEquals("medium", cached.reasoningDefaultEffort)
    }

    @Test
    fun failedFetchPreservesPreviouslyCachedModels() = runTest {
        val cache = InMemoryOpenRouterModelCache(
            initialEntries = listOf(
                OpenRouterCatalogEntry(
                    id = "anthropic/claude-sonnet-4",
                    name = "Claude Sonnet 4",
                    pricing = ModelPricing(inputUsdPer1M = 3.0, outputUsdPer1M = 15.0),
                ),
            ),
        )
        val engine = MockEngine {
            respond(
                content = "Service Unavailable",
                status = HttpStatusCode.ServiceUnavailable,
            )
        }
        val client = OpenRouterModelCatalogClient(HttpClient(engine), cache)

        val result = client.fetchModels(query = "claude")
        assertTrue(result.isFailure)
        assertEquals(3.0, client.getCachedPricing("anthropic/claude-sonnet-4")?.inputUsdPer1M)
        assertEquals(1, client.searchCached("claude").size)
    }

    @Test
    fun parsesCapabilityMetadataAndCachesItWithPricing() = runTest {
        val engine = MockEngine {
            respond(
                content = """
                    {
                      "data": [
                        {
                          "id": "openai/gpt-realtime-2.1",
                          "name": "OpenAI GPT Realtime 2.1",
                          "pricing": { "prompt": "0.000004", "completion": "0.000024" },
                          "architecture": {
                            "input_modalities": ["text", "audio"],
                            "output_modalities": ["text", "audio"]
                          },
                          "endpoints": ["/api/v1/chat/completions"]
                        },
                        {
                          "id": "anthropic/claude-sonnet-4",
                          "name": "Claude Sonnet 4",
                          "architecture": {
                            "input_modalities": ["text"],
                            "output_modalities": ["text"]
                          },
                          "endpoints": ["/api/v1/chat/completions"]
                        }
                      ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val cache = InMemoryOpenRouterModelCache()
        val client = OpenRouterModelCatalogClient(HttpClient(engine), cache)

        val models = client.fetchModels().getOrThrow()
        assertEquals(2, models.size)

        val realtime = models.first { it.id == "openai/gpt-realtime-2.1" }
        assertEquals(listOf("text", "audio"), realtime.inputModalities)
        assertEquals(listOf("text", "audio"), realtime.outputModalities)
        assertEquals(listOf("/api/v1/chat/completions"), realtime.endpoints)

        val text = models.first { it.id == "anthropic/claude-sonnet-4" }
        assertEquals(listOf("text"), text.inputModalities)
        assertEquals(listOf("text"), text.outputModalities)
        assertEquals(listOf("/api/v1/chat/completions"), text.endpoints)

        // Capability metadata survives the cache upsert performed by fetchModels.
        val cached = client.searchCached("gpt-realtime").single()
        assertEquals(listOf("text", "audio"), cached.inputModalities)
        assertEquals(listOf("text", "audio"), cached.outputModalities)
        assertEquals(listOf("/api/v1/chat/completions"), cached.endpoints)
    }

    @Test
    fun searchCachedAppliesPerRoleCapabilityPredicate() = runTest {
        fun entry(
            id: String,
            inputModalities: List<String> = emptyList(),
            outputModalities: List<String> = emptyList(),
            endpoints: List<String> = emptyList(),
        ) = OpenRouterCatalogEntry(
            id = id,
            name = id,
            inputModalities = inputModalities,
            outputModalities = outputModalities,
            endpoints = endpoints,
        )

        val chatEndpoint = listOf("/api/v1/chat/completions")
        val cache = InMemoryOpenRouterModelCache(
            initialEntries = listOf(
                entry(
                    id = "openai/gpt-realtime-2.1",
                    inputModalities = listOf("text", "audio"),
                    outputModalities = listOf("text", "audio"),
                    endpoints = chatEndpoint,
                ),
                entry(
                    id = "anthropic/claude-sonnet-4",
                    inputModalities = listOf("text"),
                    outputModalities = listOf("text"),
                    endpoints = chatEndpoint,
                ),
                entry(
                    id = "deepgram/nova-3",
                    inputModalities = listOf("audio"),
                    outputModalities = listOf("transcription"),
                    endpoints = listOf("/api/v1/audio/transcriptions"),
                ),
                entry(
                    id = "elevenlabs/eleven-flash-v2.5",
                    inputModalities = listOf("text"),
                    outputModalities = listOf("speech"),
                    endpoints = listOf("/api/v1/audio/speech"),
                ),
                // Cached before capability metadata existed: no modalities/endpoints.
                entry(id = "some/legacy-model"),
            ),
        )
        val client = OpenRouterModelCatalogClient(HttpClient(MockEngine { respond("") }), cache)

        // Without a role the legacy name-only behaviour is preserved.
        assertEquals(5, client.searchCached("").size)

        assertEquals(
            listOf("openai/gpt-realtime-2.1"),
            client.searchCached("", ModelRole.VOICE).map { it.id },
        )
        assertEquals(
            listOf("deepgram/nova-3"),
            client.searchCached("", ModelRole.CHAT_STT).map { it.id },
        )
        assertEquals(
            listOf("elevenlabs/eleven-flash-v2.5"),
            client.searchCached("", ModelRole.CHAT_TTS).map { it.id },
        )
        // Text roles tolerate the metadata-less legacy entry; strict roles above do not.
        val textIds = listOf("anthropic/claude-sonnet-4", "some/legacy-model")
        assertEquals(textIds, client.searchCached("", ModelRole.SUMMARIZATION).map { it.id })
        assertEquals(textIds, client.searchCached("", ModelRole.CHAT_AGENT).map { it.id })

        // Query and role filters compose.
        assertTrue(client.searchCached("claude", ModelRole.CHAT_STT).isEmpty())
        assertEquals(
            listOf("openai/gpt-realtime-2.1"),
            client.searchCached("realtime", ModelRole.VOICE).map { it.id },
        )
    }
}
