package de.franzsw.ststutor.chat.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OpenRouterSttProviderTest {

    @Test
    fun sendsBase64AudioAndTargetLanguageAndReturnsTranscript() = runTest {
        var capturedUrl = ""
        var capturedAuth = ""
        var capturedBody = ""

        val engine = MockEngine { request ->
            capturedUrl = request.url.toString()
            capturedAuth = request.headers[HttpHeaders.Authorization].orEmpty()
            capturedBody = request.body.toByteArray().decodeToString()
            respond(
                content = """{"text": "Szia, hogy vagy?"}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        val provider = OpenRouterSttProvider(HttpClient(engine))
        val result = provider.transcribe(
            audioBytes = byteArrayOf(1, 2, 3, 4),
            format = "m4a",
            language = "hu",
            model = "elevenlabs/scribe-v3",
            apiKey = "or-key",
        )

        assertTrue(result.isSuccess)
        assertEquals("Szia, hogy vagy?", result.getOrNull())
        assertEquals(OpenRouterSttProvider.ENDPOINT, capturedUrl)
        assertEquals("Bearer or-key", capturedAuth)

        val bodyJson = Json.parseToJsonElement(capturedBody).jsonObject
        assertEquals("elevenlabs/scribe-v3", bodyJson["model"]?.jsonPrimitive?.content)
        assertEquals("hu", bodyJson["language"]?.jsonPrimitive?.content)
        val inputAudio = bodyJson["input_audio"]?.jsonObject
        assertEquals("m4a", inputAudio?.get("format")?.jsonPrimitive?.content)
        assertEquals("AQIDBA==", inputAudio?.get("data")?.jsonPrimitive?.content)
    }

    @Test
    fun auth401ReturnsFailure() = runTest {
        val engine = MockEngine {
            respond(content = "Unauthorized", status = HttpStatusCode.Unauthorized)
        }
        val provider = OpenRouterSttProvider(HttpClient(engine))
        val result = provider.transcribe(
            audioBytes = byteArrayOf(1, 2),
            format = "m4a",
            language = "hu",
            model = "deepgram/nova-3",
            apiKey = "bad-key",
        )
        assertTrue(result.isFailure)
    }
}
