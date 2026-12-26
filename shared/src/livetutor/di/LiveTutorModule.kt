package de.franzsw.ststutor.livetutor.di

import de.franzsw.ststutor.livetutor.data.GrokVoiceProvider
import de.franzsw.ststutor.livetutor.data.OpenAiCompatibleSessionSummarizer
import de.franzsw.ststutor.livetutor.data.OpenAiVoiceProvider
import de.franzsw.ststutor.livetutor.data.OpenRouterVoiceProvider
import de.franzsw.ststutor.livetutor.data.SessionSummaryRepositoryImpl
import de.franzsw.ststutor.livetutor.domain.DefaultProviderRegistry
import de.franzsw.ststutor.livetutor.domain.ProviderRegistry
import de.franzsw.ststutor.livetutor.domain.SessionSummarizer
import de.franzsw.ststutor.livetutor.domain.SessionSummaryRepository
import de.franzsw.ststutor.livetutor.domain.SpeechToSpeechProvider
import de.franzsw.ststutor.livetutor.domain.TutorPromptBuilder
import de.franzsw.ststutor.livetutor.domain.TutorSessionController
import de.franzsw.ststutor.livetutor.domain.TutorToolExecutor
import de.franzsw.ststutor.livetutor.presentation.LiveTutorViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.websocket.WebSockets
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.bind
import org.koin.dsl.module

val livetutorModule = module {
    single<HttpClient> {
        HttpClient(get<HttpClientEngine>()) {
            install(WebSockets)
            // No global timeouts (long-lived livetutor WebSockets must not be cut);
            // chat providers set per-request connect/socket/request timeouts.
            install(HttpTimeout)
        }
    }
    single { GrokVoiceProvider(httpClient = get()) } bind SpeechToSpeechProvider::class
    single { OpenAiVoiceProvider(httpClient = get()) } bind SpeechToSpeechProvider::class
    single { OpenRouterVoiceProvider(httpClient = get()) } bind SpeechToSpeechProvider::class
    single<ProviderRegistry> {
        DefaultProviderRegistry(providers = getAll<SpeechToSpeechProvider>())
    }
    single { TutorPromptBuilder() }
    single { TutorToolExecutor(vocabularyPort = get()) }
    single<SessionSummaryRepository> { SessionSummaryRepositoryImpl(dao = get()) }
    single<SessionSummarizer> {
        OpenAiCompatibleSessionSummarizer(
            httpClient = get(),
            usageRepository = getOrNull(),
            catalogClient = getOrNull(),
        )
    }
    factory {
        TutorSessionController(
            settingsPort = get(),
            vocabularyPort = get(),
            providerRegistry = get(),
            audioController = get(),
            promptBuilder = get(),
            toolExecutor = get(),
            usagePort = get(),
        )
    }
    viewModel {
        LiveTutorViewModel(
            sessionController = get(),
            settingsPort = get(),
            usagePort = get(),
            summaryRepository = get(),
            sessionSummarizer = get(),
            toastManager = get(),
        )
    }
}
