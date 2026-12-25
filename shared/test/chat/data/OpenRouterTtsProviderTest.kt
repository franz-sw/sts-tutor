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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OpenRouterTtsProviderTest {

    @Test
    fun sendsVoiceResponseFormatMp3AndElevenLabsLanguageCode() = runTest {
        var capturedUrl = ""
        var capturedAuth = ""
        var capturedBody = ""
        val mp3Bytes = byteArrayOf(0x49, 0x44, 0x33, 0x03)

        val engine = MockEngine { request ->
            capturedUrl = request.url.toString()
            capturedAuth = request.headers[HttpHeaders.Authorization].orEmpty()
            capturedBody = request.body.toByteArray().decodeToString()
            respond(
                content = mp3Bytes,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "audio/mpeg"),
            )
        }

        val provider = OpenRouterTtsProvider(HttpClient(engine))
        val result = provider.synthesize(
            text = "Jó reggelt!",
            voiceId = "polm59PrdXp5lKpce2EG",
            language = "hu",
            model = "elevenlabs/eleven-v4-turbo",
            apiKey = "or-key",
        )

        assertTrue(result.isSuccess)
        assertContentEquals(mp3Bytes, result.getOrThrow())
        assertEquals(OpenRouterTtsProvider.ENDPOINT, capturedUrl)
        assertEquals("Bearer or-key", capturedAuth)

        val bodyJson = Json.parseToJsonElement(capturedBody).jsonObject
        assertEquals("elevenlabs/eleven-v4-turbo", bodyJson["model"]?.jsonPrimitive?.content)
        assertEquals("Jó reggelt!", bodyJson["input"]?.jsonPrimitive?.content)
        assertEquals("polm59PrdXp5lKpce2EG", bodyJson["voice"]?.jsonPrimitive?.content)
        assertEquals("mp3", bodyJson["response_format"]?.jsonPrimitive?.content)
        val langCode = bodyJson["provider"]?.jsonObject
            ?.get("options")?.jsonObject
            ?.get("elevenlabs")?.jsonObject
            ?.get("language_code")?.jsonPrimitive?.content
        assertEquals("hu", langCode)
    }

    @Test
    fun http500ReturnsFailure() = runTest {
        val engine = MockEngine {
            respond(content = "Server error", status = HttpStatusCode.InternalServerError)
        }
        val provider = OpenRouterTtsProvider(HttpClient(engine))
        val result = provider.synthesize(
            text = "Hello",
            voiceId = "polm59PrdXp5lKpce2EG",
            language = "en",
            model = "elevenlabs/eleven-flash-v2.5",
            apiKey = "or-key",
        )
        assertTrue(result.isFailure)
    }
}
