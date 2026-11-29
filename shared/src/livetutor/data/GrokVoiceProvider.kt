package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.ModelOption
import de.franzsw.ststutor.livetutor.domain.RealtimeVoiceSession
import de.franzsw.ststutor.livetutor.domain.SpeechToSpeechProvider
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class GrokVoiceProvider internal constructor(
    private val socketFactory: GrokSocketFactory,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : SpeechToSpeechProvider {

    constructor(httpClient: HttpClient) : this(
        socketFactory = KtorGrokSocketFactory(httpClient),
        dispatcher = Dispatchers.Default,
    )

    override val id: String = PROVIDER_ID
    override val displayName: String = DISPLAY_NAME
    override val supportedModels: List<ModelOption> = SUPPORTED_MODELS
    override val defaultModelName: String = DEFAULT_MODEL

    override fun createSession(config: VoiceSessionConfig): RealtimeVoiceSession {
        val resolvedModel = config.modelName.ifBlank { DEFAULT_MODEL }
        return GrokRealtimeSession(
            config = config.copy(modelName = resolvedModel),
            socketFactory = socketFactory,
            dispatcher = dispatcher,
        )
    }

    companion object {
        const val PROVIDER_ID = "grok_voice"
        const val DISPLAY_NAME = "xAI Grok Voice 3.0"
        const val DEFAULT_MODEL = "grok-voice-3.0"
        const val LATEST_MODEL = "grok-voice-latest"
        val SUPPORTED_MODELS: List<ModelOption> = listOf(
            ModelOption(id = DEFAULT_MODEL, displayName = "Grok Voice 3.0"),
            ModelOption(id = LATEST_MODEL, displayName = "Grok Voice (Latest)"),
        )
    }
}
