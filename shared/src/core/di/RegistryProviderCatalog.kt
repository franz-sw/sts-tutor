package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.pricing.BuiltInModelRates
import de.franzsw.ststutor.core.pricing.BuiltInReasoningSupport
import de.franzsw.ststutor.core.pricing.OpenRouterCatalogEntry
import de.franzsw.ststutor.core.pricing.OpenRouterModelCatalogClient
import de.franzsw.ststutor.livetutor.domain.ProviderRegistry
import de.franzsw.ststutor.settings.domain.ModelRole
import de.franzsw.ststutor.settings.domain.ProviderCatalog
import de.franzsw.ststutor.settings.domain.ProviderModelOption
import de.franzsw.ststutor.settings.domain.ProviderOption
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class RegistryProviderCatalog(
    private val providerRegistry: ProviderRegistry,
    private val openRouterCatalogClient: OpenRouterModelCatalogClient? = null,
    private val httpClient: HttpClient? = null,
    private val credentialStore: SecureCredentialStore? = null,
) : ProviderCatalog {

    private val json = Json { ignoreUnknownKeys = true }

    override fun availableProviders(): List<ProviderOption> =
        providerRegistry.availableProviders().map {
            ProviderOption(id = it.id, displayName = it.displayName)
        }

    override fun modelsForProvider(providerId: String): List<ProviderModelOption> =
        providerRegistry.getProvider(providerId)
            ?.supportedModels
            ?.map {
                ProviderModelOption(
                    id = it.id,
                    displayName = it.displayName,
                    pricing = BuiltInModelRates.lookup(it.id),
                    supportedReasoningEfforts = BuiltInReasoningSupport.supportedEfforts(it.id),
                    reasoningMandatory = isReasoningMandatory(it.id),
                )
            }
            ?: emptyList()

    override fun defaultModelNameForProvider(providerId: String): String? =
        providerRegistry.getProvider(providerId)?.defaultModelName

    override fun summarizationModelsForProvider(providerId: String): List<ProviderModelOption> {
        val registered = providerRegistry.getProvider(providerId)
            ?.supportedSummarizationModels
            ?.map {
                ProviderModelOption(
                    id = it.id,
                    displayName = it.displayName,
                    pricing = BuiltInModelRates.lookup(it.id),
                    supportedReasoningEfforts = BuiltInReasoningSupport.supportedEfforts(it.id),
                    reasoningMandatory = isReasoningMandatory(it.id),
                )
            }
        if (!registered.isNullOrEmpty()) return registered
        return if (providerId == OPENROUTER_PROVIDER_ID) OPENROUTER_TEXT_MODELS else emptyList()
    }

    override fun defaultSummarizationModelNameForProvider(providerId: String): String? {
        val registered = providerRegistry.getProvider(providerId)?.defaultSummarizationModelName
        if (!registered.isNullOrBlank()) return registered
        return if (providerId == OPENROUTER_PROVIDER_ID) OPENROUTER_TEXT_MODELS.firstOrNull()?.id else null
    }

    override fun defaultProviderId(): String? =
        providerRegistry.availableProviders().firstOrNull()?.id

    override fun availableChatSttProviders(): List<ProviderOption> = listOf(OPENROUTER_PROVIDER)

    override fun chatSttModelsForProvider(providerId: String): List<ProviderModelOption> =
        when (providerId) {
            OPENROUTER_PROVIDER_ID -> OPENROUTER_STT_MODELS
            else -> emptyList()
        }

    override fun defaultChatSttModelNameForProvider(providerId: String): String? =
        chatSttModelsForProvider(providerId).firstOrNull()?.id

    override fun availableChatTtsProviders(): List<ProviderOption> = listOf(OPENROUTER_PROVIDER)

    override fun chatTtsModelsForProvider(providerId: String): List<ProviderModelOption> =
        when (providerId) {
            OPENROUTER_PROVIDER_ID -> OPENROUTER_TTS_MODELS
            else -> emptyList()
        }

    override fun defaultChatTtsModelNameForProvider(providerId: String): String? =
        chatTtsModelsForProvider(providerId).firstOrNull()?.id

    override fun availableChatAgentProviders(): List<ProviderOption> {
        val liveProviders = availableProviders()
        return if (liveProviders.any { it.id == OPENROUTER_PROVIDER_ID }) {
            liveProviders
        } else {
            liveProviders + OPENROUTER_PROVIDER
        }
    }

    override fun chatAgentModelsForProvider(providerId: String): List<ProviderModelOption> =
        summarizationModelsForProvider(providerId)

    override fun defaultChatAgentModelNameForProvider(providerId: String): String? =
        defaultSummarizationModelNameForProvider(providerId)

    /**
     * Cache-aware reasoning support mirroring the runtime precedence:
     * OpenRouter cached catalog metadata wins when present and non-empty,
     * then the built-in table, then unsupported. Non-OpenRouter providers
     * never consult the cache.
     */
    override suspend fun supportedReasoningEfforts(
        providerId: String,
        modelId: String,
    ): Set<ReasoningEffort> {
        if (providerId != OPENROUTER_PROVIDER_ID) {
            return BuiltInReasoningSupport.supportedEfforts(modelId)
        }
        val cached = openRouterCatalogClient?.getCachedReasoningEfforts(modelId)
        return cached?.takeIf { it.isNotEmpty() }
            ?: BuiltInReasoningSupport.supportedEfforts(modelId)
    }

    override suspend fun searchModels(
        providerId: String,
        role: ModelRole,
        query: String,
    ): Result<List<ProviderModelOption>> {
        val trimmedQuery = query.trim()
        val local = localModelsFor(providerId, role)

        // VOICE is allowlist-only: the provider's built-in realtime models are
        // the source of truth (no catalog field marks realtime support, and
        // chat-audio/music models pass any modality test yet cannot serve the
        // realtime endpoint). For direct OpenAI/xAI providers the remote
        // fetch is therefore skipped entirely; on OpenRouter remote entries
        // may only enrich pricing/reasoning for allowlisted ids (below).
        if (role == ModelRole.VOICE && providerId != OPENROUTER_PROVIDER_ID) {
            return Result.success(filterOptions(local, trimmedQuery))
        }

        if (providerId == OPENROUTER_PROVIDER_ID && openRouterCatalogClient != null) {
            val (outputModalities, endpoints) = when (role) {
                // Fetched only to enrich allowlisted voice models (see above).
                ModelRole.VOICE -> "audio" to null
                ModelRole.CHAT_STT -> "transcription" to null
                // Dedicated speech modality, not generic "audio" (which also
                // matches chat-completions audio and music models).
                ModelRole.CHAT_TTS -> "speech" to null
                ModelRole.SUMMARIZATION, ModelRole.CHAT_AGENT ->
                    "text" to OpenRouterCatalogEntry.CHAT_COMPLETIONS_ENDPOINT
            }
            val remote = openRouterCatalogClient.fetchModels(
                query = trimmedQuery.ifEmpty { null },
                outputModalities = outputModalities,
                endpoints = endpoints,
            )
            if (remote.isSuccess) {
                val remoteOptions = remote.getOrThrow()
                    .filter { it.isOfferedForRole(role, local) }
                    .map { entry -> entry.toModelOption() }
                return Result.success(mergeAndFilter(local = local, remote = remoteOptions, query = trimmedQuery))
            }
            // Same per-role predicate as the live path (searchCached), plus the
            // voice allowlist, so the offline fallback cannot leak models.
            val cachedOptions = openRouterCatalogClient.searchCached(trimmedQuery, role)
                .filter { it.isOfferedForRole(role, local) }
                .map { entry -> entry.toModelOption() }
            return Result.success(mergeAndFilter(local = local, remote = cachedOptions, query = trimmedQuery))
        }

        val modelsUrl = when (providerId) {
            "openai_realtime" -> OPENAI_MODELS_URL
            "grok_voice" -> XAI_MODELS_URL
            else -> null
        }
        val apiKey = if (modelsUrl != null) credentialStore?.getApiKey(providerId)?.trim() else null
        if (modelsUrl != null && httpClient != null && !apiKey.isNullOrBlank()) {
            val remote = fetchOpenAiStyleModels(modelsUrl, apiKey)
            if (remote.isSuccess) {
                // /v1/models carries no capability metadata, so text roles
                // exclude known non-chat families by id pattern (VOICE never
                // reaches this path — see the allowlist return above).
                val remoteOptions = remote.getOrThrow().filter { option ->
                    !isTextRole(role) || !isNonChatModelId(option.id)
                }
                return Result.success(mergeAndFilter(local = local, remote = remoteOptions, query = trimmedQuery))
            }
        }

        return Result.success(filterOptions(local, trimmedQuery))
    }

    /**
     * Whether a catalog [entry] may be offered for [role]: voice entries must
     * be on the provider allowlist ([local] ids), other roles must prove the
     * role's capability via modality/endpoint metadata, and text roles
     * additionally drop known non-chat ids. OpenRouter forwards only the
     * matched provider's `provider.options`, so speech models from other
     * vendors tolerate the hardcoded ElevenLabs TTS options and the full
     * `speech` set is kept for CHAT_TTS.
     */
    private fun OpenRouterCatalogEntry.isOfferedForRole(
        role: ModelRole,
        local: List<ProviderModelOption>,
    ): Boolean = when (role) {
        ModelRole.VOICE -> local.any { it.id == id }
        else -> supportsRole(role) && (!isTextRole(role) || !isNonChatModelId(id))
    }

    private fun OpenRouterCatalogEntry.toModelOption(): ProviderModelOption {
        val (efforts, mandatory) = reasoningSupportFor(this)
        return ProviderModelOption(
            id = id,
            displayName = name,
            pricing = pricing.takeIf { it.hasAnyRate } ?: BuiltInModelRates.lookup(id),
            supportedReasoningEfforts = efforts,
            reasoningMandatory = mandatory,
        )
    }

    private fun isTextRole(role: ModelRole): Boolean =
        role == ModelRole.SUMMARIZATION || role == ModelRole.CHAT_AGENT

    /**
     * Id patterns for models that cannot serve chat-completions text calls
     * (realtime voice, embeddings, rerank, transcription, TTS, image and
     * audio-chat models), used where the provider exposes no capability
     * metadata (direct OpenAI/xAI `/v1/models`) and as a second layer on
     * OpenRouter text results.
     */
    private fun isNonChatModelId(modelId: String): Boolean {
        val normalized = modelId.trim().lowercase()
        return normalized.contains("realtime") ||
            normalized.contains("grok-voice") ||
            normalized.contains("gpt-audio") ||
            normalized.contains("embedding") ||
            normalized.contains("rerank") ||
            normalized.contains("whisper") ||
            normalized.contains("scribe") ||
            normalized.contains("transcri") ||
            normalized.contains("tts-") ||
            normalized.startsWith("tts") ||
            normalized.contains("dall-e") ||
            normalized.contains("gpt-image") ||
            normalized.contains("imagen") ||
            normalized.contains("stable-diffusion") ||
            normalized.contains("sdxl")
    }

    private suspend fun fetchOpenAiStyleModels(
        url: String,
        apiKey: String,
    ): Result<List<ProviderModelOption>> = runCatching {
        val response = httpClient!!.get(url) {
            header(HttpHeaders.Authorization, "Bearer $apiKey")
        }
        if (!response.status.isSuccess()) {
            error("Model list request failed with HTTP ${response.status.value}")
        }
        val parsed = json.decodeFromString<OpenAiModelsResponse>(response.bodyAsText())
        parsed.data
            .map { it.id.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .map { id ->
                ProviderModelOption(
                    id = id,
                    displayName = id,
                    pricing = BuiltInModelRates.lookup(id),
                    supportedReasoningEfforts = BuiltInReasoningSupport.supportedEfforts(id),
                    reasoningMandatory = isReasoningMandatory(id),
                )
            }
    }

    /**
     * Hybrid reasoning-support resolution mirroring pricing: OpenRouter
     * catalog metadata wins when present, then the built-in table, then
     * unsupported (custom/unknown models).
     */
    private fun reasoningSupportFor(entry: OpenRouterCatalogEntry): Pair<Set<ReasoningEffort>, Boolean> {
        // Same precedence as supportedReasoningEfforts and the runtime: a
        // non-empty catalog resolution wins; an empty one (no list, or only
        // dropped levels such as "max") falls through to the built-in table.
        val resolved = entry.resolvedReasoningEfforts()
        if (resolved.isNotEmpty()) {
            return resolved to entry.reasoningMandatory
        }
        val builtIn = BuiltInReasoningSupport.supportedEfforts(entry.id)
        return builtIn to (builtIn.isNotEmpty() && ReasoningEffort.NONE !in builtIn)
    }

    private fun isReasoningMandatory(modelId: String): Boolean =
        BuiltInReasoningSupport.supportedEfforts(modelId).let {
            it.isNotEmpty() && ReasoningEffort.NONE !in it
        }

    private fun mergeAndFilter(
        local: List<ProviderModelOption>,
        remote: List<ProviderModelOption>,
        query: String,
    ): List<ProviderModelOption> {
        val merged = linkedMapOf<String, ProviderModelOption>()
        local.forEach { merged[it.id] = it }
        remote.forEach { option ->
            val existing = merged[option.id]
            merged[option.id] = if (existing == null) {
                option
            } else {
                existing.copy(
                    pricing = option.pricing ?: existing.pricing,
                    supportedReasoningEfforts = option.supportedReasoningEfforts.ifEmpty {
                        existing.supportedReasoningEfforts
                    },
                    reasoningMandatory = if (option.supportedReasoningEfforts.isNotEmpty()) {
                        option.reasoningMandatory
                    } else {
                        existing.reasoningMandatory
                    },
                )
            }
        }
        return filterOptions(merged.values.toList(), query)
    }

    private fun filterOptions(
        options: List<ProviderModelOption>,
        query: String,
    ): List<ProviderModelOption> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return options
        return options.filter {
            it.id.lowercase().contains(normalized) ||
                it.displayName.lowercase().contains(normalized)
        }
    }

    @Serializable
    private data class OpenAiModelsResponse(
        val data: List<OpenAiModelItem> = emptyList(),
    )

    @Serializable
    private data class OpenAiModelItem(
        val id: String = "",
    )

    private companion object {
        const val OPENROUTER_PROVIDER_ID = "openrouter"
        const val OPENAI_MODELS_URL = "https://api.openai.com/v1/models"
        const val XAI_MODELS_URL = "https://api.x.ai/v1/models"

        val OPENROUTER_PROVIDER = ProviderOption(
            id = OPENROUTER_PROVIDER_ID,
            displayName = "OpenRouter",
        )
        val OPENROUTER_STT_MODELS = listOf(
            ProviderModelOption(
                id = "elevenlabs/scribe-v3",
                displayName = "ElevenLabs Scribe v3",
                pricing = BuiltInModelRates.lookup("elevenlabs/scribe-v3"),
            ),
            ProviderModelOption(
                id = "deepgram/nova-3",
                displayName = "Deepgram Nova-3",
                pricing = BuiltInModelRates.lookup("deepgram/nova-3"),
            ),
        )
        val OPENROUTER_TTS_MODELS = listOf(
            ProviderModelOption(
                id = "elevenlabs/eleven-flash-v2.5",
                displayName = "ElevenLabs Flash v2.5",
                pricing = BuiltInModelRates.lookup("elevenlabs/eleven-flash-v2.5"),
            ),
            ProviderModelOption(
                id = "elevenlabs/eleven-v4-turbo",
                displayName = "ElevenLabs v4 Turbo",
                pricing = BuiltInModelRates.lookup("elevenlabs/eleven-v4-turbo"),
            ),
        )
        val OPENROUTER_TEXT_MODELS = listOf(
            ProviderModelOption(
                id = "openai/gpt-5.4-mini",
                displayName = "OpenAI GPT-5.4 Mini",
                pricing = BuiltInModelRates.lookup("gpt-5.4-mini"),
                supportedReasoningEfforts = BuiltInReasoningSupport.supportedEfforts("gpt-5.4-mini"),
            ),
            ProviderModelOption(
                id = "x-ai/grok-4.7",
                displayName = "xAI Grok 4.7",
                pricing = BuiltInModelRates.lookup("grok-4.7"),
                supportedReasoningEfforts = BuiltInReasoningSupport.supportedEfforts("grok-4.7"),
                reasoningMandatory = true,
            ),
        )
    }
}
