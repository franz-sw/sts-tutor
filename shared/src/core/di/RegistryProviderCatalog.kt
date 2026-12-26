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

    override suspend fun searchModels(
        providerId: String,
        role: ModelRole,
        query: String,
    ): Result<List<ProviderModelOption>> {
        val trimmedQuery = query.trim()
        val local = localModelsFor(providerId, role)
        if (providerId == OPENROUTER_PROVIDER_ID && openRouterCatalogClient != null) {
            val outputModalities = when (role) {
                ModelRole.VOICE, ModelRole.CHAT_TTS -> "audio"
                ModelRole.SUMMARIZATION, ModelRole.CHAT_AGENT -> "text"
                ModelRole.CHAT_STT -> null
            }
            val remote = openRouterCatalogClient.fetchModels(
                query = trimmedQuery.ifEmpty { null },
                outputModalities = outputModalities,
            )
            if (remote.isSuccess) {
                val remoteOptions = remote.getOrThrow().map { entry ->
                    val (efforts, mandatory) = reasoningSupportFor(entry)
                    ProviderModelOption(
                        id = entry.id,
                        displayName = entry.name,
                        pricing = entry.pricing.takeIf { it.hasAnyRate } ?: BuiltInModelRates.lookup(entry.id),
                        supportedReasoningEfforts = efforts,
                        reasoningMandatory = mandatory,
                    )
                }
                return Result.success(mergeAndFilter(local = local, remote = remoteOptions, query = trimmedQuery))
            }
            val cachedOptions = openRouterCatalogClient.searchCached(trimmedQuery).map { entry ->
                val (efforts, mandatory) = reasoningSupportFor(entry)
                ProviderModelOption(
                    id = entry.id,
                    displayName = entry.name,
                    pricing = entry.pricing.takeIf { it.hasAnyRate } ?: BuiltInModelRates.lookup(entry.id),
                    supportedReasoningEfforts = efforts,
                    reasoningMandatory = mandatory,
                )
            }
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
                return Result.success(mergeAndFilter(local = local, remote = remote.getOrThrow(), query = trimmedQuery))
            }
        }

        return Result.success(filterOptions(local, trimmedQuery))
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
        if (entry.reasoningSupportedEfforts.isNotEmpty()) {
            return entry.resolvedReasoningEfforts() to entry.reasoningMandatory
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
