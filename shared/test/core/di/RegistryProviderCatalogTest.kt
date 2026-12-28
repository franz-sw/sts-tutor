package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.pricing.BuiltInModelRates
import de.franzsw.ststutor.core.pricing.BuiltInReasoningSupport
import de.franzsw.ststutor.core.pricing.InMemoryOpenRouterModelCache
import de.franzsw.ststutor.core.pricing.OpenRouterModelCatalogClient
import de.franzsw.ststutor.livetutor.domain.DefaultProviderRegistry
import de.franzsw.ststutor.livetutor.domain.ModelOption
import de.franzsw.ststutor.livetutor.domain.RealtimeVoiceSession
import de.franzsw.ststutor.livetutor.domain.SpeechToSpeechProvider
import de.franzsw.ststutor.livetutor.domain.ToolCallResult
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import de.franzsw.ststutor.livetutor.domain.VoiceSessionEvent
import de.franzsw.ststutor.settings.domain.ModelRole
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegistryProviderCatalogTest {

    private class StubProvider(
        override val id: String,
        override val displayName: String,
        override val supportedModels: List<ModelOption>,
        override val defaultModelName: String,
        override val supportedSummarizationModels: List<ModelOption>,
        override val defaultSummarizationModelName: String,
    ) : SpeechToSpeechProvider {
        override fun createSession(config: VoiceSessionConfig): RealtimeVoiceSession =
            object : RealtimeVoiceSession {
                override val events: Flow<VoiceSessionEvent> = emptyFlow()
                override suspend fun connect() = Unit
                override suspend fun disconnect() = Unit
                override suspend fun sendAudioChunk(pcmBytes: ByteArray) = Unit
                override suspend fun submitToolResult(result: ToolCallResult) = Unit
                override suspend fun interrupt() = Unit
            }
    }

    private fun grokStub() = StubProvider(
        id = "grok_voice",
        displayName = "xAI",
        supportedModels = listOf(
            ModelOption(id = "grok-voice-3.0", displayName = "Grok Voice 3.0"),
            ModelOption(id = "grok-voice-latest", displayName = "Grok Voice (Latest)"),
        ),
        defaultModelName = "grok-voice-3.0",
        supportedSummarizationModels = listOf(
            ModelOption(id = "grok-4.7", displayName = "Grok 4.7"),
            ModelOption(id = "grok-4.6", displayName = "Grok 4.6"),
        ),
        defaultSummarizationModelName = "grok-4.7",
    )

    private fun openRouterStub() = StubProvider(
        id = "openrouter",
        displayName = "OpenRouter",
        supportedModels = listOf(
            ModelOption(id = "openai/gpt-realtime-2.1", displayName = "OpenAI GPT Realtime 2.1"),
        ),
        defaultModelName = "openai/gpt-realtime-2.1",
        supportedSummarizationModels = listOf(
            ModelOption(id = "openai/gpt-5.4-mini", displayName = "OpenAI GPT-5.4 Mini"),
        ),
        defaultSummarizationModelName = "openai/gpt-5.4-mini",
    )

    private fun openAiStub() = StubProvider(
        id = "openai_realtime",
        displayName = "OpenAI",
        supportedModels = listOf(ModelOption("gpt-realtime-2.1", "GPT Realtime 2.1")),
        defaultModelName = "gpt-realtime-2.1",
        supportedSummarizationModels = listOf(ModelOption("gpt-5.4-mini", "GPT-5.4 Mini")),
        defaultSummarizationModelName = "gpt-5.4-mini",
    )

    private fun credentialStoreWithKey(keyedProviderId: String) = object : SecureCredentialStore {
        override suspend fun saveApiKey(providerId: String, apiKey: String) = Unit
        override suspend fun getApiKey(providerId: String): String? =
            if (providerId == keyedProviderId) "test-key" else null
        override suspend fun hasApiKey(providerId: String): Boolean = providerId == keyedProviderId
        override suspend fun clearApiKey(providerId: String) = Unit
        override fun observeHasKey(providerId: String): Flow<Boolean> = flowOf(providerId == keyedProviderId)
    }

    @Test
    fun mapsProviderAndModelOptionsPreservingIdsAndDisplayNames() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(listOf(grokStub())))

        assertEquals(
            listOf(de.franzsw.ststutor.settings.domain.ProviderOption(id = "grok_voice", displayName = "xAI")),
            catalog.availableProviders(),
        )
        assertEquals(
            listOf(
                de.franzsw.ststutor.settings.domain.ProviderModelOption(
                    id = "grok-voice-3.0",
                    displayName = "Grok Voice 3.0",
                    pricing = BuiltInModelRates.lookup("grok-voice-3.0"),
                    supportedReasoningEfforts = BuiltInReasoningSupport.supportedEfforts("grok-voice-3.0"),
                ),
                de.franzsw.ststutor.settings.domain.ProviderModelOption(
                    id = "grok-voice-latest",
                    displayName = "Grok Voice (Latest)",
                    pricing = BuiltInModelRates.lookup("grok-voice-latest"),
                    supportedReasoningEfforts = BuiltInReasoningSupport.supportedEfforts("grok-voice-latest"),
                ),
            ),
            catalog.modelsForProvider("grok_voice"),
        )
    }

    @Test
    fun defaultModelIsContainedInSupportedModels() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(listOf(grokStub())))

        val models = catalog.modelsForProvider("grok_voice")
        val defaultModel = catalog.defaultModelNameForProvider("grok_voice")

        assertEquals("grok-voice-3.0", defaultModel)
        assertTrue(models.any { it.id == defaultModel })

        val summarizationModels = catalog.summarizationModelsForProvider("grok_voice")
        val defaultSummarizationModel = catalog.defaultSummarizationModelNameForProvider("grok_voice")
        assertEquals(listOf("grok-4.7", "grok-4.6"), summarizationModels.map { it.id })
        assertEquals("grok-4.7", defaultSummarizationModel)
        assertTrue(summarizationModels.any { it.id == defaultSummarizationModel })
    }

    @Test
    fun defaultProviderIsFirstAvailableProvider() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(listOf(grokStub())))

        assertEquals("grok_voice", catalog.defaultProviderId())
    }

    @Test
    fun unknownProviderReturnsEmptyModelsAndNullDefault() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(listOf(grokStub())))

        assertTrue(catalog.modelsForProvider("unknown_provider").isEmpty())
        assertNull(catalog.defaultModelNameForProvider("unknown_provider"))
    }

    @Test
    fun emptyRegistryReturnsEmptyProvidersAndNullDefaultProvider() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(emptyList()))

        assertTrue(catalog.availableProviders().isEmpty())
        assertNull(catalog.defaultProviderId())
    }

    @Test
    fun chatSttTtsAndAgentProvidersAndModelsAreExposed() {
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(listOf(grokStub())))

        assertEquals(listOf("openrouter"), catalog.availableChatSttProviders().map { it.id })
        assertEquals(
            listOf("elevenlabs/scribe-v3", "deepgram/nova-3"),
            catalog.chatSttModelsForProvider("openrouter").map { it.id },
        )
        assertEquals("elevenlabs/scribe-v3", catalog.defaultChatSttModelNameForProvider("openrouter"))

        assertEquals(listOf("openrouter"), catalog.availableChatTtsProviders().map { it.id })
        assertEquals(
            listOf("elevenlabs/eleven-flash-v2.5", "elevenlabs/eleven-v4-turbo"),
            catalog.chatTtsModelsForProvider("openrouter").map { it.id },
        )
        assertEquals("elevenlabs/eleven-flash-v2.5", catalog.defaultChatTtsModelNameForProvider("openrouter"))

        assertEquals(listOf("grok_voice", "openrouter"), catalog.availableChatAgentProviders().map { it.id })
        assertEquals(listOf("grok-4.7", "grok-4.6"), catalog.chatAgentModelsForProvider("grok_voice").map { it.id })
        assertEquals("grok-4.7", catalog.defaultChatAgentModelNameForProvider("grok_voice"))
    }

    @Test
    fun reasoningSupportResolvesBuiltInUnsupportedAndOpenRouterMetadata() = runTest {
        val stub = StubProvider(
            id = "grok_voice",
            displayName = "xAI",
            supportedModels = listOf(ModelOption(id = "grok-voice-3.0", displayName = "Grok Voice 3.0")),
            defaultModelName = "grok-voice-3.0",
            supportedSummarizationModels = listOf(
                ModelOption(id = "grok-4.7", displayName = "Grok 4.7"),
                ModelOption(id = "grok-4.20-non-reasoning", displayName = "Grok 4.20 Non-Reasoning"),
                ModelOption(id = "custom-acme-model", displayName = "Custom Acme"),
            ),
            defaultSummarizationModelName = "grok-4.7",
        )
        val catalog = RegistryProviderCatalog(DefaultProviderRegistry(listOf(stub)))

        val summarization = catalog.summarizationModelsForProvider("grok_voice")
        val grok47 = summarization.first { it.id == "grok-4.7" }
        assertEquals(
            setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.XHIGH),
            grok47.supportedReasoningEfforts,
        )
        assertTrue(grok47.reasoningMandatory)

        // Bundled non-reasoning and unknown/custom models report no support.
        assertTrue(summarization.first { it.id == "grok-4.20-non-reasoning" }.supportedReasoningEfforts.isEmpty())
        assertTrue(summarization.first { it.id == "custom-acme-model" }.supportedReasoningEfforts.isEmpty())

        // Voice models expose the Grok binary scale without the mandatory flag.
        val voice = catalog.modelsForProvider("grok_voice").single()
        assertEquals(
            setOf(ReasoningEffort.NONE, ReasoningEffort.HIGH),
            voice.supportedReasoningEfforts,
        )
        assertEquals(false, voice.reasoningMandatory)

        // OpenRouter catalog metadata wins, with mandatory excluding "none".
        val engine = MockEngine {
            respond(
                content = """
                    {
                      "data": [
                        {
                          "id": "some/mandatory-model",
                          "name": "Mandatory Model",
                          "reasoning": {
                            "mandatory": true,
                            "supported_efforts": ["high", "low", "none"],
                            "default_effort": "high"
                          }
                        }
                      ]
                    }
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val openRouterCatalog = RegistryProviderCatalog(
            providerRegistry = DefaultProviderRegistry(listOf(stub)),
            openRouterCatalogClient = OpenRouterModelCatalogClient(HttpClient(engine), InMemoryOpenRouterModelCache()),
        )
        val searched = openRouterCatalog.searchModels("openrouter", ModelRole.CHAT_AGENT, "mandatory").getOrThrow()
        val mandatoryModel = searched.single { it.id == "some/mandatory-model" }
        assertEquals(
            setOf(ReasoningEffort.LOW, ReasoningEffort.HIGH),
            mandatoryModel.supportedReasoningEfforts,
        )
        assertTrue(mandatoryModel.reasoningMandatory)
    }

    @Test
    fun searchModelsQueriesOpenRouterAndOpenAiWhenKeyedAndFallsBackLocally() = runTest {
        val engine = MockEngine { request ->
            val url = request.url.toString()
            when {
                url.startsWith("https://openrouter.ai/api/v1/models") -> respond(
                    content = """
                        {
                          "data": [
                            {
                              "id": "anthropic/claude-sonnet-4",
                              "name": "Claude Sonnet 4",
                              "pricing": {"prompt": "0.000003", "completion": "0.000015"}
                            }
                          ]
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
                url == "https://api.openai.com/v1/models" -> respond(
                    content = """{"data":[{"id":"gpt-realtime-2.1"},{"id":"gpt-4o-realtime-preview"}]}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
                else -> respond(content = "Not Found", status = HttpStatusCode.NotFound)
            }
        }
        val httpClient = HttpClient(engine)
        val openRouterClient = OpenRouterModelCatalogClient(httpClient, InMemoryOpenRouterModelCache())
        val credentialStore = object : SecureCredentialStore {
            override suspend fun saveApiKey(providerId: String, apiKey: String) = Unit
            override suspend fun getApiKey(providerId: String): String? =
                if (providerId == "openai_realtime") "oa-key" else null
            override suspend fun hasApiKey(providerId: String): Boolean = providerId == "openai_realtime"
            override suspend fun clearApiKey(providerId: String) = Unit
            override fun observeHasKey(providerId: String): Flow<Boolean> = flowOf(providerId == "openai_realtime")
        }
        val openAiStub = StubProvider(
            id = "openai_realtime",
            displayName = "OpenAI",
            supportedModels = listOf(ModelOption("gpt-realtime-2.1", "GPT Realtime 2.1")),
            defaultModelName = "gpt-realtime-2.1",
            supportedSummarizationModels = listOf(ModelOption("gpt-5.4-mini", "GPT-5.4 Mini")),
            defaultSummarizationModelName = "gpt-5.4-mini",
        )
        val catalog = RegistryProviderCatalog(
            providerRegistry = DefaultProviderRegistry(listOf(grokStub(), openAiStub)),
            openRouterCatalogClient = openRouterClient,
            httpClient = httpClient,
            credentialStore = credentialStore,
        )

        val openRouterResults = catalog.searchModels("openrouter", ModelRole.CHAT_AGENT, "claude").getOrThrow()
        assertEquals(listOf("anthropic/claude-sonnet-4"), openRouterResults.map { it.id })
        assertNotNull(openRouterResults.single().pricing)

        // Direct-provider VOICE search is allowlist-only and skips the remote
        // fetch, so only the built-in realtime model matches (never
        // "gpt-4o-realtime-preview" from the /v1/models payload).
        val openAiResults = catalog.searchModels("openai_realtime", ModelRole.VOICE, "realtime").getOrThrow()
        assertEquals(listOf("gpt-realtime-2.1"), openAiResults.map { it.id })

        // Unkeyed grok_voice falls back to local filtering
        val grokResults = catalog.searchModels("grok_voice", ModelRole.VOICE, "latest").getOrThrow()
        assertEquals(listOf("grok-voice-latest"), grokResults.map { it.id })
    }

    @Test
    fun voiceSearchIsAllowlistOnlyAndSkipsDirectFetch() = runTest {
        val requestedUrls = mutableListOf<String>()
        val engine = MockEngine { request ->
            requestedUrls += request.url.toString()
            respond(
                content = """
                    {"data":[
                      {"id":"gpt-4o"},
                      {"id":"whisper-1"},
                      {"id":"tts-1"},
                      {"id":"text-embedding-3-small"},
                      {"id":"gpt-realtime-2.1"},
                      {"id":"gpt-4o-realtime-preview"}
                    ]}
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val catalog = RegistryProviderCatalog(
            providerRegistry = DefaultProviderRegistry(listOf(openAiStub())),
            httpClient = HttpClient(engine),
            credentialStore = credentialStoreWithKey("openai_realtime"),
        )

        val results = catalog.searchModels("openai_realtime", ModelRole.VOICE, "").getOrThrow()
        assertEquals(listOf("gpt-realtime-2.1"), results.map { it.id })
        // The direct /v1/models fetch is skipped for VOICE: the allowlist is
        // authoritative and remote ids (even realtime-named ones not on it)
        // never enter the picker.
        assertTrue(requestedUrls.none { it.contains("api.openai.com") })

        val noMatch = catalog.searchModels("openai_realtime", ModelRole.VOICE, "4o").getOrThrow()
        assertTrue(noMatch.isEmpty())
    }

    @Test
    fun openRouterSearchFiltersByRoleAndQueriesRoleModalities() = runTest {
        val requestedUrls = mutableListOf<String>()
        val mixedPayload = """
            {"data":[
              {"id":"openai/gpt-audio","name":"GPT Audio",
               "architecture":{"input_modalities":["text","audio"],"output_modalities":["text","audio"]},
               "endpoints":["/api/v1/chat/completions"]},
              {"id":"google/lyria-3-pro","name":"Lyria Music",
               "architecture":{"input_modalities":["text"],"output_modalities":["audio"]},
               "endpoints":["/api/v1/chat/completions"]},
              {"id":"anthropic/claude-sonnet-4","name":"Claude Sonnet 4",
               "architecture":{"input_modalities":["text"],"output_modalities":["text"]},
               "endpoints":["/api/v1/chat/completions"]},
              {"id":"elevenlabs/eleven-flash-v2.5","name":"Eleven Flash",
               "architecture":{"input_modalities":["text"],"output_modalities":["speech"]},
               "endpoints":["/api/v1/audio/speech"]},
              {"id":"mistralai/voxtral-mini-tts-2603","name":"Voxtral Mini TTS",
               "architecture":{"input_modalities":["text"],"output_modalities":["speech"]},
               "endpoints":["/api/v1/audio/speech"]},
              {"id":"deepgram/nova-3","name":"Deepgram Nova-3",
               "architecture":{"input_modalities":["audio"],"output_modalities":["transcription"]},
               "endpoints":["/api/v1/audio/transcriptions"]},
              {"id":"openai/gpt-realtime-2.1","name":"GPT Realtime 2.1",
               "architecture":{"input_modalities":["text","audio"],"output_modalities":["text","audio"]},
               "endpoints":["/api/v1/chat/completions"]}
            ]}
        """.trimIndent()
        val engine = MockEngine { request ->
            requestedUrls += request.url.toString()
            respond(
                content = mixedPayload,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val catalog = RegistryProviderCatalog(
            providerRegistry = DefaultProviderRegistry(listOf(openRouterStub())),
            openRouterCatalogClient = OpenRouterModelCatalogClient(HttpClient(engine), InMemoryOpenRouterModelCache()),
        )

        // VOICE: only the allowlisted realtime model; gpt-audio/music dropped.
        val voice = catalog.searchModels("openrouter", ModelRole.VOICE, "").getOrThrow()
        assertEquals(listOf("openai/gpt-realtime-2.1"), voice.map { it.id })
        assertTrue(requestedUrls.last().contains("output_modalities=audio"))

        // STT: dedicated transcription models only (built-in list + remote).
        val stt = catalog.searchModels("openrouter", ModelRole.CHAT_STT, "").getOrThrow()
        assertEquals(listOf("elevenlabs/scribe-v3", "deepgram/nova-3"), stt.map { it.id })
        assertTrue(requestedUrls.last().contains("output_modalities=transcription"))

        // TTS: the full speech set is kept, including the non-ElevenLabs
        // Voxtral model — OpenRouter forwards only the matched provider's
        // options, so the hardcoded ElevenLabs options are tolerated.
        val tts = catalog.searchModels("openrouter", ModelRole.CHAT_TTS, "").getOrThrow()
        assertEquals(
            listOf("elevenlabs/eleven-flash-v2.5", "elevenlabs/eleven-v4-turbo", "mistralai/voxtral-mini-tts-2603"),
            tts.map { it.id },
        )
        assertTrue(requestedUrls.last().contains("output_modalities=speech"))

        // Text roles: text chat-completions models only.
        val summarization = catalog.searchModels("openrouter", ModelRole.SUMMARIZATION, "").getOrThrow()
        assertEquals(listOf("openai/gpt-5.4-mini", "anthropic/claude-sonnet-4"), summarization.map { it.id })
        val summarizationUrl = requestedUrls.last().replace("%2f", "/", ignoreCase = true)
        assertTrue(summarizationUrl.contains("output_modalities=text"))
        assertTrue(summarizationUrl.contains("endpoints=/api/v1/chat/completions"))

        val chatAgent = catalog.searchModels("openrouter", ModelRole.CHAT_AGENT, "").getOrThrow()
        assertEquals(listOf("openai/gpt-5.4-mini", "anthropic/claude-sonnet-4"), chatAgent.map { it.id })
        val chatAgentUrl = requestedUrls.last().replace("%2f", "/", ignoreCase = true)
        assertTrue(chatAgentUrl.contains("output_modalities=text"))
        assertTrue(chatAgentUrl.contains("endpoints=/api/v1/chat/completions"))
    }

    @Test
    fun supportedReasoningEffortsPrefersOpenRouterCacheThenBuiltIn() = runTest {
        fun cachedEntry(
            id: String,
            supportedEfforts: List<String> = emptyList(),
        ) = de.franzsw.ststutor.core.pricing.OpenRouterCatalogEntry(
            id = id,
            name = id,
            reasoningSupportedEfforts = supportedEfforts,
        )

        val cache = InMemoryOpenRouterModelCache(
            initialEntries = listOf(
                cachedEntry("anthropic/claude-sonnet-5.6", listOf("max", "xhigh", "high", "low")),
                cachedEntry("x-ai/grok-4.7", listOf("high")),
                cachedEntry("openai/gpt-5.4-mini"),
            ),
        )
        val catalog = RegistryProviderCatalog(
            providerRegistry = DefaultProviderRegistry(listOf(grokStub(), openRouterStub())),
            openRouterCatalogClient = OpenRouterModelCatalogClient(
                HttpClient(MockEngine { respond("") }),
                cache,
            ),
        )

        // Searched model absent from the built-in table: catalog wins, "max" dropped.
        assertEquals(
            setOf(ReasoningEffort.LOW, ReasoningEffort.HIGH, ReasoningEffort.XHIGH),
            catalog.supportedReasoningEfforts("openrouter", "anthropic/claude-sonnet-5.6"),
        )
        // Cached subset for a built-in model wins over the built-in set (runtime parity).
        assertEquals(
            setOf(ReasoningEffort.HIGH),
            catalog.supportedReasoningEfforts("openrouter", "x-ai/grok-4.7"),
        )
        // Cached entry without efforts falls through to the built-in table.
        assertEquals(
            BuiltInReasoningSupport.supportedEfforts("gpt-5.4-mini"),
            catalog.supportedReasoningEfforts("openrouter", "openai/gpt-5.4-mini"),
        )
        // Non-OpenRouter providers never consult the cache.
        assertEquals(
            BuiltInReasoningSupport.supportedEfforts("grok-4.7"),
            catalog.supportedReasoningEfforts("grok_voice", "grok-4.7"),
        )
        // Unknown models stay unsupported.
        assertTrue(catalog.supportedReasoningEfforts("openrouter", "some/unknown-model").isEmpty())
    }

    @Test
    fun directTextSearchExcludesNonChatModelIds() = runTest {
        val engine = MockEngine {
            respond(
                content = """
                    {"data":[
                      {"id":"gpt-4o"},
                      {"id":"gpt-5.4"},
                      {"id":"whisper-1"},
                      {"id":"tts-1"},
                      {"id":"text-embedding-3-small"},
                      {"id":"gpt-realtime-2.1"},
                      {"id":"grok-voice-3.0"},
                      {"id":"dall-e-3"},
                      {"id":"gpt-image-1"}
                    ]}
                """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val catalog = RegistryProviderCatalog(
            providerRegistry = DefaultProviderRegistry(listOf(openAiStub())),
            httpClient = HttpClient(engine),
            credentialStore = credentialStoreWithKey("openai_realtime"),
        )

        val summarization = catalog.searchModels("openai_realtime", ModelRole.SUMMARIZATION, "").getOrThrow()
        assertEquals(listOf("gpt-5.4-mini", "gpt-4o", "gpt-5.4"), summarization.map { it.id })

        val chatAgent = catalog.searchModels("openai_realtime", ModelRole.CHAT_AGENT, "").getOrThrow()
        assertEquals(listOf("gpt-5.4-mini", "gpt-4o", "gpt-5.4"), chatAgent.map { it.id })
    }

    @Test
    fun openRouterCachedFallbackAppliesSameRoleFiltering() = runTest {
        fun cachedEntry(
            id: String,
            inputModalities: List<String> = emptyList(),
            outputModalities: List<String> = emptyList(),
            endpoints: List<String> = emptyList(),
        ) = de.franzsw.ststutor.core.pricing.OpenRouterCatalogEntry(
            id = id,
            name = id,
            inputModalities = inputModalities,
            outputModalities = outputModalities,
            endpoints = endpoints,
        )

        val chatEndpoint = listOf("/api/v1/chat/completions")
        val cache = InMemoryOpenRouterModelCache(
            initialEntries = listOf(
                cachedEntry(
                    id = "openai/gpt-realtime-2.1",
                    inputModalities = listOf("text", "audio"),
                    outputModalities = listOf("text", "audio"),
                    endpoints = chatEndpoint,
                ),
                cachedEntry(
                    id = "openai/gpt-audio",
                    inputModalities = listOf("text", "audio"),
                    outputModalities = listOf("text", "audio"),
                    endpoints = chatEndpoint,
                ),
                cachedEntry(
                    id = "anthropic/claude-sonnet-4",
                    inputModalities = listOf("text"),
                    outputModalities = listOf("text"),
                    endpoints = chatEndpoint,
                ),
                cachedEntry(
                    id = "deepgram/nova-3",
                    inputModalities = listOf("audio"),
                    outputModalities = listOf("transcription"),
                    endpoints = listOf("/api/v1/audio/transcriptions"),
                ),
                cachedEntry(id = "some/legacy-model"),
            ),
        )
        val engine = MockEngine {
            respond(content = "Service Unavailable", status = HttpStatusCode.ServiceUnavailable)
        }
        val catalog = RegistryProviderCatalog(
            providerRegistry = DefaultProviderRegistry(listOf(openRouterStub())),
            openRouterCatalogClient = OpenRouterModelCatalogClient(HttpClient(engine), cache),
        )

        // Offline: the voice allowlist still drops the cached gpt-audio entry.
        val voice = catalog.searchModels("openrouter", ModelRole.VOICE, "").getOrThrow()
        assertEquals(listOf("openai/gpt-realtime-2.1"), voice.map { it.id })

        val stt = catalog.searchModels("openrouter", ModelRole.CHAT_STT, "").getOrThrow()
        assertEquals(listOf("elevenlabs/scribe-v3", "deepgram/nova-3"), stt.map { it.id })

        val summarization = catalog.searchModels("openrouter", ModelRole.SUMMARIZATION, "").getOrThrow()
        assertEquals(
            listOf("openai/gpt-5.4-mini", "anthropic/claude-sonnet-4", "some/legacy-model"),
            summarization.map { it.id },
        )
    }
}
