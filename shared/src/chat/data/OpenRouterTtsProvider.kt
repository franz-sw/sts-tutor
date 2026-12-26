package de.franzsw.ststutor.chat.data

import de.franzsw.ststutor.chat.domain.TextToSpeechProvider
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.plugins.timeout
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class OpenRouterTtsProvider(
    private val httpClient: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : TextToSpeechProvider {

    override suspend fun synthesize(
        text: String,
        voiceId: String,
        language: String,
        model: String,
        apiKey: String,
    ): Result<ByteArray> {
        if (text.isBlank()) {
            return Result.failure(IllegalArgumentException("Cannot synthesize blank text."))
        }
        if (apiKey.isBlank()) {
            return Result.failure(IllegalArgumentException("OpenRouter API key is missing."))
        }
        if (model.isBlank()) {
            return Result.failure(IllegalArgumentException("TTS model is not configured."))
        }
        if (voiceId.isBlank()) {
            return Result.failure(IllegalArgumentException("TTS voice ID is not configured."))
        }

        val normalizedLang = language.trim().ifBlank { null }
        val payload = TtsRequest(
            model = model.trim(),
            input = text.trim(),
            voice = voiceId.trim(),
            responseFormat = "mp3",
            provider = normalizedLang?.let { lang ->
                TtsProviderRouting(
                    options = TtsProviderOptions(
                        elevenlabs = ElevenLabsOptions(languageCode = lang),
                    ),
                )
            },
        )

        return try {
            val response = httpClient.post(ENDPOINT) {
                header(HttpHeaders.Authorization, "Bearer ${apiKey.trim()}")
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(TtsRequest.serializer(), payload))
                timeout {
                    connectTimeoutMillis = 30_000
                    socketTimeoutMillis = TTS_SOCKET_TIMEOUT_MS
                    requestTimeoutMillis = TTS_SOCKET_TIMEOUT_MS
                }
            }
            if (!response.status.isSuccess()) {
                val statusCode = response.status.value
                val message = if (statusCode == 401 || statusCode == 403) {
                    "OpenRouter authentication failed ($statusCode) during speech synthesis."
                } else {
                    "Speech synthesis failed with HTTP $statusCode."
                }
                return Result.failure(IllegalStateException(message))
            }

            val bytes = response.readRawBytes()
            if (bytes.isEmpty()) {
                return Result.failure(IllegalStateException("Speech synthesis returned empty audio."))
            }
            Result.success(bytes)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            Result.failure(throwable)
        }
    }

    @Serializable
    private data class TtsRequest(
        val model: String,
        val input: String,
        val voice: String,
        @SerialName("response_format") val responseFormat: String,
        val provider: TtsProviderRouting? = null,
    )

    @Serializable
    private data class TtsProviderRouting(
        val options: TtsProviderOptions,
    )

    @Serializable
    private data class TtsProviderOptions(
        val elevenlabs: ElevenLabsOptions,
    )

    @Serializable
    private data class ElevenLabsOptions(
        @SerialName("language_code") val languageCode: String,
    )

    companion object {
        const val ENDPOINT = "https://openrouter.ai/api/v1/audio/speech"
        const val TTS_SOCKET_TIMEOUT_MS = 120_000L
    }
}
