package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.ModelOption
import de.franzsw.ststutor.livetutor.domain.RealtimeVoiceSession
import de.franzsw.ststutor.livetutor.domain.SpeechToSpeechProvider
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class OpenAiVoiceProvider internal constructor(
    private val socketFactory: OpenAiSocketFactory,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : SpeechToSpeechProvider {

    constructor(httpClient: HttpClient) : this(
        socketFactory = KtorOpenAiSocketFactory(httpClient),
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
        return OpenAiRealtimeSession(
            config = config.copy(modelName = resolvedModel),
            socketFactory = socketFactory,
            dispatcher = dispatcher,
        )
    }

    companion object {
        const val PROVIDER_ID = "openai_realtime"
        const val DISPLAY_NAME = "OpenAI"
        const val DEFAULT_MODEL = "gpt-realtime-2.1"
        const val MINI_MODEL = "gpt-realtime-2.1-mini"
        val SUPPORTED_MODELS: List<ModelOption> = listOf(
            ModelOption(id = DEFAULT_MODEL, displayName = "GPT Realtime 2.1"),
            ModelOption(id = MINI_MODEL, displayName = "GPT Realtime 2.1 Mini"),
        )
        const val DEFAULT_SUMMARIZATION_MODEL = "gpt-5.4-mini"
        val SUPPORTED_SUMMARIZATION_MODELS: List<ModelOption> = listOf(
            ModelOption(id = "gpt-5.4-mini", displayName = "GPT-5.4 Mini"),
            ModelOption(id = "gpt-5.4", displayName = "GPT-5.4"),
            ModelOption(id = "gpt-6.3-astra", displayName = "GPT-6.3 Astra"),
            ModelOption(id = "gpt-6.2-sol", displayName = "GPT-6.2 Sol"),
            ModelOption(id = "gpt-6-luna", displayName = "GPT-6 Luna"),
        )
    }
}
