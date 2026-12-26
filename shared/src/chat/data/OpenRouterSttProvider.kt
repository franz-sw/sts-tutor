package de.franzsw.ststutor.chat.data

import de.franzsw.ststutor.chat.domain.SpeechToTextProvider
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
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class OpenRouterSttProvider(
    private val httpClient: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : SpeechToTextProvider {

    @OptIn(ExperimentalEncodingApi::class)
    override suspend fun transcribe(
        audioBytes: ByteArray,
        format: String,
        language: String,
        model: String,
        apiKey: String,
    ): Result<String> {
        if (audioBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Audio recording is empty."))
        }
        if (apiKey.isBlank()) {
            return Result.failure(IllegalArgumentException("OpenRouter API key is missing."))
        }
        if (model.isBlank()) {
            return Result.failure(IllegalArgumentException("STT model is not configured."))
        }

        val payload = SttRequest(
            model = model.trim(),
            inputAudio = SttInputAudio(
                data = Base64.encode(audioBytes),
                format = format.trim().ifBlank { "m4a" },
            ),
            language = language.trim().ifBlank { null },
        )

        return try {
            val response = httpClient.post(ENDPOINT) {
                header(HttpHeaders.Authorization, "Bearer ${apiKey.trim()}")
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(SttRequest.serializer(), payload))
                timeout {
                    connectTimeoutMillis = 30_000
                    socketTimeoutMillis = STT_SOCKET_TIMEOUT_MS
                    requestTimeoutMillis = STT_SOCKET_TIMEOUT_MS
                }
            }
            val bodyText = response.bodyAsText()
            if (!response.status.isSuccess()) {
                val statusCode = response.status.value
                val message = if (statusCode == 401 || statusCode == 403) {
                    "OpenRouter authentication failed ($statusCode) during transcription."
                } else {
                    "Transcription failed with HTTP $statusCode."
                }
                return Result.failure(IllegalStateException(message))
            }

            val parsed = json.decodeFromString(SttResponse.serializer(), bodyText)
            val text = parsed.text?.trim().orEmpty()
            if (text.isEmpty()) {
                return Result.failure(IllegalStateException("Transcription returned empty text."))
            }
            Result.success(text)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            Result.failure(throwable)
        }
    }

    @Serializable
    private data class SttRequest(
        val model: String,
        @SerialName("input_audio") val inputAudio: SttInputAudio,
        val language: String? = null,
    )

    @Serializable
    private data class SttInputAudio(
        val data: String,
        val format: String,
    )

    @Serializable
    private data class SttResponse(
        val text: String? = null,
    )

    companion object {
        const val ENDPOINT = "https://openrouter.ai/api/v1/audio/transcriptions"
        const val STT_SOCKET_TIMEOUT_MS = 120_000L
    }
}
