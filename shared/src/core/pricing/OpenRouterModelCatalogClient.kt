package de.franzsw.ststutor.core.pricing

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.settings.domain.ModelRole
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class OpenRouterCatalogEntry(
    val id: String,
    val name: String,
    val pricing: ModelPricing = ModelPricing(),
    val reasoningSupportedEfforts: List<String> = emptyList(),
    val reasoningDefaultEffort: String? = null,
    val reasoningMandatory: Boolean = false,
    val inputModalities: List<String> = emptyList(),
    val outputModalities: List<String> = emptyList(),
    val endpoints: List<String> = emptyList(),
) {
    /**
     * Whether this entry's catalog metadata proves it can serve [role].
     *
     * Strict roles (voice/STT/TTS) require the relevant modality to be
     * present, so entries cached before capability metadata existed (all
     * lists empty) never match them. Text roles stay lenient for entries
     * without any metadata, but once modalities are known the model must
     * output text (and no audio/speech/transcription) and serve the
     * chat-completions endpoint when endpoints are known. The voice
     * modality test is necessary but not sufficient — `gpt-audio` also
     * passes it — so the provider allowlist in `RegistryProviderCatalog`
     * remains the authority for the voice role.
     */
    fun supportsRole(role: ModelRole): Boolean = when (role) {
        ModelRole.VOICE ->
            "audio" in inputModalities && "audio" in outputModalities
        ModelRole.CHAT_STT -> "transcription" in outputModalities
        ModelRole.CHAT_TTS -> "speech" in outputModalities
        ModelRole.SUMMARIZATION, ModelRole.CHAT_AGENT ->
            ("text" in outputModalities || outputModalities.isEmpty()) &&
                "audio" !in outputModalities &&
                "speech" !in outputModalities &&
                "transcription" !in outputModalities &&
                (endpoints.isEmpty() || endpoints.any { it.contains(CHAT_COMPLETIONS_ENDPOINT) })
    }
    /**
     * Reasoning efforts offered for this model: known wire values only
     * (provider-only levels such as `max` and `auto` are dropped), with
     * `none` removed when reasoning is mandatory for the model.
     */
    fun resolvedReasoningEfforts(): Set<ReasoningEffort> {
        val efforts = reasoningSupportedEfforts.mapNotNull { wireName ->
            ReasoningEffort.entries.firstOrNull {
                it.wireName.equals(wireName.trim(), ignoreCase = true)
            }?.takeIf { it != ReasoningEffort.AUTO }
        }.toSet()
        return if (reasoningMandatory) efforts - ReasoningEffort.NONE else efforts
    }

    companion object {
        const val CHAT_COMPLETIONS_ENDPOINT = "/api/v1/chat/completions"
    }
}

interface OpenRouterModelCache {
    fun observeCachedModels(): Flow<List<OpenRouterCatalogEntry>>
    suspend fun getCachedModels(): List<OpenRouterCatalogEntry>
    suspend fun upsertModels(entries: List<OpenRouterCatalogEntry>)
}

class InMemoryOpenRouterModelCache(
    initialEntries: List<OpenRouterCatalogEntry> = emptyList(),
) : OpenRouterModelCache {
    private val state = MutableStateFlow(initialEntries)

    override fun observeCachedModels(): Flow<List<OpenRouterCatalogEntry>> = state.asStateFlow()

    override suspend fun getCachedModels(): List<OpenRouterCatalogEntry> = state.value

    override suspend fun upsertModels(entries: List<OpenRouterCatalogEntry>) {
        if (entries.isEmpty()) return
        state.update { current ->
            val merged = current.associateBy { it.id }.toMutableMap()
            entries.forEach { merged[it.id] = it }
            merged.values.toList()
        }
    }
}

class OpenRouterModelCatalogClient(
    private val httpClient: HttpClient,
    private val cache: OpenRouterModelCache = InMemoryOpenRouterModelCache(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun observeCachedModels(): Flow<List<OpenRouterCatalogEntry>> = cache.observeCachedModels()

    suspend fun getCachedPricing(modelId: String): ModelPricing? =
        cache.getCachedModels().firstOrNull { it.id == modelId.trim() }?.pricing

    suspend fun getCachedReasoningEfforts(modelId: String): Set<ReasoningEffort>? =
        cache.getCachedModels().firstOrNull { it.id == modelId.trim() }?.resolvedReasoningEfforts()

    suspend fun searchCached(
        query: String,
        role: ModelRole? = null,
    ): List<OpenRouterCatalogEntry> {
        val normalized = query.trim().lowercase()
        return cache.getCachedModels().filter { entry ->
            (normalized.isEmpty() ||
                entry.id.lowercase().contains(normalized) ||
                entry.name.lowercase().contains(normalized)) &&
                (role == null || entry.supportsRole(role))
        }
    }

    suspend fun fetchModels(
        query: String? = null,
        outputModalities: String? = null,
        endpoints: String? = null,
        limit: Int? = 50,
    ): Result<List<OpenRouterCatalogEntry>> = runCatching {
        val response = httpClient.get(MODELS_URL) {
            query?.trim()?.takeIf { it.isNotEmpty() }?.let { parameter("q", it) }
            outputModalities?.trim()?.takeIf { it.isNotEmpty() }?.let { parameter("output_modalities", it) }
            endpoints?.trim()?.takeIf { it.isNotEmpty() }?.let { parameter("endpoints", it) }
            limit?.takeIf { it > 0 }?.let { parameter("limit", it) }
        }
        if (!response.status.isSuccess()) {
            error("OpenRouter catalog request failed with HTTP ${response.status.value}")
        }
        val entries = parseModelsJson(response.bodyAsText())
        cache.upsertModels(entries)
        entries
    }

    fun parseModelsJson(rawJson: String): List<OpenRouterCatalogEntry> {
        val payload = json.decodeFromString<OpenRouterModelsResponse>(rawJson)
        return payload.data.mapNotNull { item ->
            val id = item.id.trim()
            if (id.isEmpty()) return@mapNotNull null
            val displayName = item.name?.trim()?.takeIf { it.isNotEmpty() } ?: id
            OpenRouterCatalogEntry(
                id = id,
                name = displayName,
                pricing = item.pricing?.toModelPricing() ?: ModelPricing(),
                reasoningSupportedEfforts = item.reasoning
                    ?.supportedEfforts
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?: emptyList(),
                reasoningDefaultEffort = item.reasoning?.defaultEffort?.trim()?.takeIf { it.isNotEmpty() },
                reasoningMandatory = item.reasoning?.mandatory ?: false,
                inputModalities = item.architecture?.inputModalities.orEmpty()
                    .map { it.trim().lowercase() }
                    .filter { it.isNotEmpty() },
                outputModalities = item.architecture?.outputModalities.orEmpty()
                    .map { it.trim().lowercase() }
                    .filter { it.isNotEmpty() },
                endpoints = item.endpoints.orEmpty()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() },
            )
        }
    }

    @Serializable
    private data class OpenRouterModelsResponse(
        val data: List<OpenRouterModelDto> = emptyList(),
    )

    @Serializable
    private data class OpenRouterModelDto(
        val id: String = "",
        val name: String? = null,
        val pricing: OpenRouterPricingDto? = null,
        val reasoning: OpenRouterReasoningDto? = null,
        val architecture: OpenRouterArchitectureDto? = null,
        val endpoints: List<String> = emptyList(),
    )

    @Serializable
    private data class OpenRouterArchitectureDto(
        @SerialName("input_modalities")
        val inputModalities: List<String> = emptyList(),
        @SerialName("output_modalities")
        val outputModalities: List<String> = emptyList(),
    )

    @Serializable
    private data class OpenRouterReasoningDto(
        @SerialName("supported_efforts")
        val supportedEfforts: List<String> = emptyList(),
        @SerialName("default_effort")
        val defaultEffort: String? = null,
        val mandatory: Boolean = false,
    )

    @Serializable
    private data class OpenRouterPricingDto(
        val prompt: String? = null,
        val completion: String? = null,
        val audio: String? = null,
        @SerialName("input_audio")
        val inputAudio: String? = null,
        @SerialName("output_audio")
        val outputAudio: String? = null,
        val request: String? = null,
    ) {
        fun toModelPricing(): ModelPricing {
            val promptPer1M = parsePerTokenToPer1M(prompt)
            val completionPer1M = parsePerTokenToPer1M(completion)
            val audioInPer1M = parsePerTokenToPer1M(inputAudio ?: audio)
            val audioOutPer1M = parsePerTokenToPer1M(outputAudio)
            val perRequest = parseNonNegative(request)
            return ModelPricing(
                inputUsdPer1M = promptPer1M,
                outputUsdPer1M = completionPer1M,
                audioInputUsdPer1M = audioInPer1M,
                audioOutputUsdPer1M = audioOutPer1M,
                perRequestUsd = perRequest,
            )
        }

        private fun parsePerTokenToPer1M(raw: String?): Double? =
            parseNonNegative(raw)?.let { it * 1_000_000.0 }

        private fun parseNonNegative(raw: String?): Double? {
            val value = raw?.trim()?.toDoubleOrNull() ?: return null
            return if (value.isFinite() && value >= 0.0) value else null
        }
    }

    companion object {
        const val MODELS_URL = "https://openrouter.ai/api/v1/models"
    }
}
