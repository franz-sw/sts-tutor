package de.franzsw.ststutor.chat.data

import de.franzsw.ststutor.chat.domain.ChatAgentProvider
import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.pricing.BuiltInReasoningSupport
import de.franzsw.ststutor.core.pricing.OpenRouterModelCatalogClient
import de.franzsw.ststutor.chat.domain.ChatAgentResponse
import de.franzsw.ststutor.chat.domain.ChatHistoryMessage
import de.franzsw.ststutor.chat.domain.ChatMessageRole
import de.franzsw.ststutor.chat.domain.ChatPracticedVocabulary
import de.franzsw.ststutor.chat.domain.ChatSavedVocabulary
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.plugins.timeout
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class OpenAiCompatibleChatAgentProvider(
    private val httpClient: HttpClient,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    },
    private val catalogClient: OpenRouterModelCatalogClient? = null,
) : ChatAgentProvider {

    override suspend fun generateTurn(
        providerId: String,
        systemPrompt: String,
        history: List<ChatHistoryMessage>,
        userMessage: String,
        model: String,
        apiKey: String,
        reasoningEffort: ReasoningEffort,
    ): Result<ChatAgentResponse> {
        if (userMessage.isBlank()) {
            return Result.failure(IllegalArgumentException("User message cannot be blank."))
        }
        if (apiKey.isBlank()) {
            return Result.failure(IllegalArgumentException("Chat Agent API key is missing."))
        }
        if (model.isBlank()) {
            return Result.failure(IllegalArgumentException("Chat Agent model is not configured."))
        }
        val endpoint = endpointForProvider(providerId)
            ?: return Result.failure(IllegalArgumentException("Unsupported Chat Agent provider: $providerId"))

        val messages = buildList {
            add(CompletionMessage(role = "system", content = systemPrompt))
            history.forEach { entry ->
                add(
                    CompletionMessage(
                        role = when (entry.role) {
                            ChatMessageRole.USER -> "user"
                            ChatMessageRole.AGENT -> "assistant"
                        },
                        content = entry.text,
                    ),
                )
            }
            add(CompletionMessage(role = "user", content = userMessage.trim()))
        }

        val trimmedModel = model.trim()
        val sentEffort = resolveSentEffort(providerId, trimmedModel, reasoningEffort)
        val isOpenRouter = providerId.trim() == OPENROUTER_PROVIDER_ID
        val payload = CompletionRequest(
            model = trimmedModel,
            temperature = if (sentEffort == null) DEFAULT_TEMPERATURE else null,
            messages = messages,
            reasoningEffort = if (sentEffort != null && !isOpenRouter) sentEffort.wireName else null,
            reasoning = if (sentEffort != null && isOpenRouter) {
                ReasoningRequest(effort = sentEffort.wireName, exclude = true)
            } else {
                null
            },
        )

        return try {
            val response = httpClient.post(endpoint) {
                header(HttpHeaders.Authorization, "Bearer ${apiKey.trim()}")
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(CompletionRequest.serializer(), payload))
                // Non-streaming reasoning models can stay silent for minutes.
                timeout {
                    connectTimeoutMillis = 30_000
                    socketTimeoutMillis = AGENT_SOCKET_TIMEOUT_MS
                    requestTimeoutMillis = AGENT_SOCKET_TIMEOUT_MS
                }
            }
            val bodyText = response.bodyAsText()
            if (!response.status.isSuccess()) {
                val statusCode = response.status.value
                val message = if (statusCode == 401 || statusCode == 403) {
                    "Chat Agent authentication failed ($statusCode)."
                } else {
                    "Chat Agent request failed with HTTP $statusCode."
                }
                return Result.failure(IllegalStateException(message))
            }

            val completion = json.decodeFromString(CompletionResponse.serializer(), bodyText)
            val rawContent = completion.choices.firstOrNull()?.message?.content
                ?: return Result.failure(IllegalStateException("Chat Agent returned no message content."))

            parseAgentJson(rawContent).map { parsed ->
                val usage = completion.usage
                if (usage != null) {
                    parsed.copy(
                        inputTokens = usage.promptTokens.coerceAtLeast(0L),
                        outputTokens = usage.completionTokens.coerceAtLeast(0L),
                        reportedCostUsd = usage.cost?.takeIf { it.isFinite() && it >= 0.0 },
                    )
                } else {
                    parsed
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            Result.failure(throwable)
        }
    }

    private fun parseAgentJson(rawContent: String): Result<ChatAgentResponse> {
        val cleaned = extractJsonObject(rawContent)
            ?: return Result.failure(IllegalStateException("Chat Agent returned invalid JSON."))
        return try {
            val dto = json.decodeFromString(AgentPayloadDto.serializer(), cleaned)
            val reply = dto.reply.trim()
            if (reply.isEmpty()) {
                return Result.failure(IllegalStateException("Chat Agent reply was empty."))
            }
            Result.success(
                ChatAgentResponse(
                    reply = reply,
                    corrections = dto.corrections.mapNotNull { it.trim().takeIf(String::isNotEmpty) },
                    savedVocabulary = dto.savedVocabulary.mapNotNull { item ->
                        val term = item.term.trim()
                        val explanation = item.explanation.trim()
                        if (term.isNotEmpty() && explanation.isNotEmpty()) {
                            ChatSavedVocabulary(term = term, explanation = explanation)
                        } else {
                            null
                        }
                    },
                    practicedVocabulary = dto.practicedVocabulary.mapNotNull { item ->
                        val term = item.term.trim()
                        if (term.isNotEmpty()) {
                            ChatPracticedVocabulary(
                                term = term,
                                contextNote = item.contextNote?.trim()?.takeIf(String::isNotEmpty),
                            )
                        } else {
                            null
                        }
                    },
                ),
            )
        } catch (throwable: Throwable) {
            Result.failure(IllegalStateException("Failed to parse Chat Agent JSON response.", throwable))
        }
    }

    private fun extractJsonObject(raw: String): String? {
        val stripped = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = stripped.indexOf('{')
        val end = stripped.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return stripped.substring(start, end + 1)
    }

    private fun endpointForProvider(providerId: String): String? =
        when (providerId.trim()) {
            "grok_voice" -> "https://api.x.ai/v1/chat/completions"
            "openai_realtime" -> "https://api.openai.com/v1/chat/completions"
            OPENROUTER_PROVIDER_ID -> "https://openrouter.ai/api/v1/chat/completions"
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
        val cached = if (providerId.trim() == OPENROUTER_PROVIDER_ID) {
            catalogClient?.getCachedReasoningEfforts(model)
        } else {
            null
        }
        val supported = cached?.takeIf { it.isNotEmpty() }
            ?: BuiltInReasoningSupport.supportedEfforts(model)
        return effort.takeIf { it in supported }
    }

    @Serializable
    private data class CompletionRequest(
        val model: String,
        val temperature: Double? = null,
        val messages: List<CompletionMessage>,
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
    private data class CompletionMessage(
        val role: String,
        val content: String,
    )

    @Serializable
    private data class CompletionResponse(
        val choices: List<CompletionChoice> = emptyList(),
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
    private data class CompletionChoice(
        val message: CompletionMessage? = null,
    )

    @Serializable
    private data class AgentPayloadDto(
        val reply: String = "",
        val corrections: List<String> = emptyList(),
        val savedVocabulary: List<SavedVocabDto> = emptyList(),
        val practicedVocabulary: List<PracticedVocabDto> = emptyList(),
    )

    @Serializable
    private data class SavedVocabDto(
        val term: String = "",
        val explanation: String = "",
    )

    @Serializable
    private data class PracticedVocabDto(
        val term: String = "",
        val contextNote: String? = null,
    )

    private companion object {
        const val DEFAULT_TEMPERATURE = 0.4
        const val OPENROUTER_PROVIDER_ID = "openrouter"
        const val AGENT_SOCKET_TIMEOUT_MS = 240_000L
    }
}
