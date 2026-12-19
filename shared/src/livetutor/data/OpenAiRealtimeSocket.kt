package de.franzsw.ststutor.livetutor.data

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.takeFrom
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readBytes
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

internal const val OPENAI_REALTIME_ENDPOINT = "wss://api.openai.com/v1/realtime"

internal interface OpenAiRealtimeSocket {
    val incomingTextFrames: Flow<String>

    suspend fun sendText(text: String)

    suspend fun close(reason: String = "Client closed")
}

internal fun interface OpenAiSocketFactory {
    suspend fun connect(modelName: String, apiKey: String): OpenAiRealtimeSocket
}

internal class KtorOpenAiSocketFactory(
    private val httpClient: HttpClient,
) : OpenAiSocketFactory {
    override suspend fun connect(modelName: String, apiKey: String): OpenAiRealtimeSocket {
        val session = httpClient.webSocketSession {
            url {
                takeFrom(OPENAI_REALTIME_ENDPOINT)
                parameters.append("model", modelName)
            }
            header(HttpHeaders.Authorization, "Bearer $apiKey")
        }
        return KtorOpenAiRealtimeSocket(session)
    }
}

internal class KtorOpenAiRealtimeSocket(
    private val session: DefaultClientWebSocketSession,
) : OpenAiRealtimeSocket {
    override val incomingTextFrames: Flow<String> = flow {
        for (frame in session.incoming) {
            when (frame) {
                is Frame.Text -> emit(frame.readText())
                is Frame.Binary -> emit(frame.readBytes().decodeToString())
                else -> Unit
            }
        }
    }

    override suspend fun sendText(text: String) {
        session.send(Frame.Text(text))
    }

    override suspend fun close(reason: String) {
        try {
            session.close(CloseReason(CloseReason.Codes.NORMAL, reason))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Socket may already be closed during teardown.
        }
    }
}
