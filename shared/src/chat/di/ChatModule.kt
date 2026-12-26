package de.franzsw.ststutor.chat.di

import de.franzsw.ststutor.chat.data.ChatSessionRepositoryImpl
import de.franzsw.ststutor.chat.data.OpenAiCompatibleChatAgentProvider
import de.franzsw.ststutor.chat.data.OpenRouterSttProvider
import de.franzsw.ststutor.chat.data.OpenRouterTtsProvider
import de.franzsw.ststutor.chat.domain.ChatAgentProvider
import de.franzsw.ststutor.chat.domain.ChatPromptBuilder
import de.franzsw.ststutor.chat.domain.ChatSessionRepository
import de.franzsw.ststutor.chat.domain.ChatTurnOrchestrator
import de.franzsw.ststutor.chat.domain.SpeechToTextProvider
import de.franzsw.ststutor.chat.domain.TextToSpeechProvider
import de.franzsw.ststutor.chat.presentation.ChatViewModel
import io.ktor.client.HttpClient
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val chatModule = module {
    single { ChatPromptBuilder() }
    single<SpeechToTextProvider> { OpenRouterSttProvider(httpClient = get<HttpClient>()) }
    single<ChatAgentProvider> {
        OpenAiCompatibleChatAgentProvider(
            httpClient = get<HttpClient>(),
            catalogClient = getOrNull(),
        )
    }
    single<TextToSpeechProvider> { OpenRouterTtsProvider(httpClient = get<HttpClient>()) }
    single<ChatSessionRepository> { ChatSessionRepositoryImpl(dao = get()) }
    single {
        ChatTurnOrchestrator(
            sttProvider = get(),
            agentProvider = get(),
            ttsProvider = get(),
            promptBuilder = get(),
            vocabularyPort = get(),
            sessionRepository = get(),
            audioStorage = get(),
            usagePort = getOrNull(),
        )
    }
    viewModel {
        ChatViewModel(
            settingsPort = get(),
            sessionRepository = get(),
            turnOrchestrator = get(),
            audioRecorder = get(),
            audioPlayer = get(),
            audioStorage = get(),
            usagePort = getOrNull(),
            toastManager = get(),
        )
    }
}
