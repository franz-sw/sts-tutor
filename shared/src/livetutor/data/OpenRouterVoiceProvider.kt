package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.ModelOption
import de.franzsw.ststutor.livetutor.domain.RealtimeVoiceSession
import de.franzsw.ststutor.livetutor.domain.SpeechToSpeechProvider
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class OpenRouterVoiceProvider internal constructor(
    private val socketFactory: OpenRouterSocketFactory,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : SpeechToSpeechProvider {

    constructor(httpClient: HttpClient) : this(
        socketFactory = KtorOpenRouterSocketFactory(httpClient),
        dispatcher = Dispatchers.Default,
    )

    override val id: String = PROVIDER_ID
    override val displayName: String = DISPLAY_NAME
    override val supportedModels: List<ModelOption> = SUPPORTED_MODELS
    override val defaultModelName: String = DEFAULT_MODEL
    override val supportedSummarizationModels: List<ModelOption> = SUPPORTED_SUMMARIZATION_MODELS
    override val defaultSummarizationModelName: String = DEFAULT_SUMMARIZATION_MODEL

    override fun createSession(config: VoiceSessionConfig): RealtimeVoiceSession {
        val resolvedModel = config.modelName.ifBlank { DEFAULT_MODEL }
        return OpenRouterRealtimeSession(
            config = config.copy(modelName = resolvedModel),
            socketFactory = socketFactory,
            dispatcher = dispatcher,
        )
    }

    companion object {
        const val PROVIDER_ID = "openrouter"
        const val DISPLAY_NAME = "OpenRouter"
        const val DEFAULT_MODEL = "openai/gpt-realtime-2.1"
        const val MINI_MODEL = "openai/gpt-realtime-2.1-mini"
        const val GROK_VOICE_MODEL = "x-ai/grok-voice"
        val SUPPORTED_MODELS: List<ModelOption> = listOf(
            ModelOption(id = DEFAULT_MODEL, displayName = "OpenAI GPT Realtime 2.1"),
            ModelOption(id = MINI_MODEL, displayName = "OpenAI GPT Realtime 2.1 Mini"),
            ModelOption(id = GROK_VOICE_MODEL, displayName = "xAI Grok Voice"),
        )
        const val DEFAULT_SUMMARIZATION_MODEL = "openai/gpt-5.4-mini"
        val SUPPORTED_SUMMARIZATION_MODELS: List<ModelOption> = listOf(
            ModelOption(id = "openai/gpt-5.4-mini", displayName = "OpenAI GPT-5.4 Mini"),
            ModelOption(id = "x-ai/grok-4.7", displayName = "xAI Grok 4.7"),
        )
    }
}
