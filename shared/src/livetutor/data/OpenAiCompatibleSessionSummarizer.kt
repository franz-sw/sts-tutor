package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.pricing.BuiltInReasoningSupport
import de.franzsw.ststutor.core.pricing.CostCalculator
import de.franzsw.ststutor.core.pricing.ModelPricing
import de.franzsw.ststutor.core.pricing.OpenRouterModelCatalogClient
import de.franzsw.ststutor.core.usage.domain.UsageCategory
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import de.franzsw.ststutor.core.usage.domain.UsageRepository
import de.franzsw.ststutor.livetutor.domain.SessionSummarizer
import de.franzsw.ststutor.livetutor.domain.SessionSummaryContent
import de.franzsw.ststutor.livetutor.domain.TranscriptRole
import de.franzsw.ststutor.livetutor.domain.TranscriptTurn
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class OpenAiCompatibleSessionSummarizer(
    private val httpClient: HttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    },
    private val usageRepository: UsageRepository? = null,
    private val catalogClient: OpenRouterModelCatalogClient? = null,
    private val customPricingLookup: (suspend (providerId: String, modelId: String) -> ModelPricing?)? = null,
) : SessionSummarizer {

    override suspend fun summarize(
        transcript: List<TranscriptTurn>,
        targetLanguage: String,
        providerId: String,
        modelName: String,
        apiKey: String,
        summarizationSystemPrompt: String,
        reasoningEffort: ReasoningEffort,
    ): Result<SessionSummaryContent> {
        if (transcript.isEmpty()) {
            return Result.failure(IllegalArgumentException("Cannot summarize an empty transcript."))
        }
        if (apiKey.isBlank()) {
            return Result.failure(IllegalArgumentException("API key is missing for summarization."))
        }
        if (modelName.isBlank()) {
            return Result.failure(IllegalArgumentException("Summarization model is not configured."))
        }
        val endpoint = endpointForProvider(providerId)
            ?: return Result.failure(IllegalArgumentException("Unsupported summarization provider: $providerId"))

        val formattedTranscript = transcript.joinToString(separator = "\n") { turn ->
            val speaker = when (turn.role) {
                TranscriptRole.USER -> "User"
                TranscriptRole.ASSISTANT -> "Tutor"
            }
            "$speaker: ${turn.text.trim()}"
        }

        val trimmedModel = modelName.trim()
        val sentEffort = resolveSentEffort(providerId, trimmedModel, reasoningEffort)
        val isOpenRouter = providerId.trim() == OpenRouterVoiceProvider.PROVIDER_ID
        val requestPayload = ChatCompletionRequest(
            model = trimmedModel,
            temperature = if (sentEffort == null) DEFAULT_TEMPERATURE else null,
            reasoningEffort = if (sentEffort != null && !isOpenRouter) sentEffort.wireName else null,
            reasoning = if (sentEffort != null && isOpenRouter) {
                ReasoningRequest(effort = sentEffort.wireName, exclude = true)
            } else {
                null
            },
            messages = listOf(
                ChatMessage(
                    role = "system",
                    content = buildSystemPrompt(
                        targetLanguage = targetLanguage,
                        summarizationSystemPrompt = summarizationSystemPrompt,
                    ),
                ),
                ChatMessage(
                    role = "user",
                    content = "Target language: $targetLanguage\n\nTranscript:\n$formattedTranscript",
                ),
            ),
        )

        return try {
            val response = httpClient.post(endpoint) {
                header(HttpHeaders.Authorization, "Bearer ${apiKey.trim()}")
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(ChatCompletionRequest.serializer(), requestPayload))
            }
            val bodyText = response.bodyAsText()
            if (!response.status.isSuccess()) {
                val statusCode = response.status.value
                val message = if (statusCode == 401 || statusCode == 403) {
                    "Authentication failed ($statusCode) while generating summary."
                } else {
                    "Summarization request failed with HTTP $statusCode."
                }
                return Result.failure(IllegalStateException(message))
            }

            val completion = json.decodeFromString(ChatCompletionResponse.serializer(), bodyText)
            val rawContent = completion.choices.firstOrNull()?.message?.content
                ?: return Result.failure(IllegalStateException("Summarization response contained no message content."))

            val parsed = parseSummaryJson(rawContent)
            if (parsed.isFailure) return parsed

            val summaryContent = parsed.getOrThrow()
            val trimmedModel = modelName.trim()
            val usageDto = completion.usage
            if (usageDto != null) {
                val rawMetrics = UsageMetrics(
                    inputTokens = usageDto.promptTokens.coerceAtLeast(0L),
                    outputTokens = usageDto.completionTokens.coerceAtLeast(0L),
                )
                val customPricing = customPricingLookup?.invoke(providerId, trimmedModel)
                val cachedPricing = catalogClient?.getCachedPricing(trimmedModel)
                val costUsd = CostCalculator.calculateCostUsd(
                    modelId = trimmedModel,
                    metrics = rawMetrics,
                    reportedCostUsd = usageDto.cost,
                    customPricing = customPricing,
                    cachedOpenRouterPricing = cachedPricing,
                )
                val finalMetrics = rawMetrics.copy(costUsd = costUsd ?: 0.0)
                if (!finalMetrics.isZero) {
                    usageRepository?.recordUsage(
                        category = UsageCategory.SUMMARIZATION,
                        modelName = trimmedModel,
                        metrics = finalMetrics,
                    )
                }
                Result.success(summaryContent.copy(usage = finalMetrics))
            } else {
                Result.success(summaryContent)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            Result.failure(
                IllegalStateException(
                    throwable.message ?: "Failed to generate session summary.",
                    throwable,
                ),
            )
        }
    }

    internal fun parseSummaryJson(rawContent: String): Result<SessionSummaryContent> {
        val cleaned = extractJsonObject(rawContent)
            ?: return Result.failure(IllegalStateException("Summarization response was not valid JSON."))
        return try {
            val parsed = json.decodeFromString(SummaryJsonPayload.serializer(), cleaned)
            val topic = parsed.topic.trim()
            val summary = parsed.summary.trim()
            if (topic.isBlank() || summary.isBlank()) {
                Result.failure(IllegalStateException("Summarization response returned blank topic or summary."))
            } else {
                Result.success(SessionSummaryContent(topic = topic, summary = summary))
            }
        } catch (throwable: Throwable) {
            Result.failure(IllegalStateException("Failed to parse summarization JSON.", throwable))
        }
    }

    private fun extractJsonObject(raw: String): String? {
        val trimmed = raw.trim()
        val unfenced = if (trimmed.startsWith("```")) {
            trimmed
                .removePrefix("```json")
                .removePrefix("```JSON")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        } else {
            trimmed
        }
        val start = unfenced.indexOf('{')
        val end = unfenced.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return unfenced.substring(start, end + 1)
    }

    internal fun buildSystemPrompt(
        targetLanguage: String,
        summarizationSystemPrompt: String = "",
    ): String {
        val instructions = summarizationSystemPrompt.trim().ifBlank { DEFAULT_SUMMARIZATION_INSTRUCTIONS }
        return """
        $instructions
        Write both "topic" and "summary" strictly in $targetLanguage.
        Respond with ONLY a valid JSON object of the form:
        {"topic":"...","summary":"..."}
        """.trimIndent()
    }

    private fun endpointForProvider(providerId: String): String? = when (providerId) {
        GrokVoiceProvider.PROVIDER_ID -> GROK_CHAT_COMPLETIONS_URL
        OpenAiVoiceProvider.PROVIDER_ID -> OPENAI_CHAT_COMPLETIONS_URL
        OpenRouterVoiceProvider.PROVIDER_ID -> OPENROUTER_CHAT_COMPLETIONS_URL
        else -> null
    }

    /**
     * Returns the effort to send, or null when it must be omitted: `Auto`
     * always omits, and an explicit effort unsupported by the selected model
     * is omitted client-side rather than sent (OpenRouter cached catalog
     * metadata wins for OpenRouter models, then the built-in table).
     */
    private suspend fun resolveSentEffort(
        providerId: String,
        model: String,
        effort: ReasoningEffort,
    ): ReasoningEffort? {
        if (effort == ReasoningEffort.AUTO) return null
        val cached = if (providerId.trim() == OpenRouterVoiceProvider.PROVIDER_ID) {
            catalogClient?.getCachedReasoningEfforts(model)
        } else {
            null
        }
        val supported = cached?.takeIf { it.isNotEmpty() }
            ?: BuiltInReasoningSupport.supportedEfforts(model)
        return effort.takeIf { it in supported }
    }

    @Serializable
    private data class ChatCompletionRequest(
        val model: String,
        val messages: List<ChatMessage>,
        val temperature: Double? = null,
        @SerialName("reasoning_effort")
        val reasoningEffort: String? = null,
        val reasoning: ReasoningRequest? = null,
    )

    @Serializable
    private data class ReasoningRequest(
        val effort: String,
        val exclude: Boolean,
    )

    @Serializable
    private data class ChatMessage(
        val role: String,
        val content: String,
    )

    @Serializable
    private data class ChatCompletionResponse(
        val choices: List<Choice> = emptyList(),
        val usage: CompletionUsage? = null,
    )

    @Serializable
    private data class CompletionUsage(
        @SerialName("prompt_tokens")
        val promptTokens: Long = 0L,
        @SerialName("completion_tokens")
        val completionTokens: Long = 0L,
        val cost: Double? = null,
    )

    @Serializable
    private data class Choice(
        val message: ChatMessage? = null,
    )

    @Serializable
    private data class SummaryJsonPayload(
        val topic: String = "",
        val summary: String = "",
    )

    companion object {
        const val DEFAULT_TEMPERATURE = 0.3
        const val GROK_CHAT_COMPLETIONS_URL = "https://api.x.ai/v1/chat/completions"
        const val OPENAI_CHAT_COMPLETIONS_URL = "https://api.openai.com/v1/chat/completions"
        const val OPENROUTER_CHAT_COMPLETIONS_URL = "https://openrouter.ai/api/v1/chat/completions"
        const val DEFAULT_SUMMARIZATION_INSTRUCTIONS =
            "You summarize language tutoring sessions.\n" +
                "\"topic\" should be a concise 3-7 word title of the conversation.\n" +
                "\"summary\" should include the topics, sentences and issues the user did and was practiced so the tutor can continue naturally next time.\n" +
                "Max 10 sentences."
    }
}
