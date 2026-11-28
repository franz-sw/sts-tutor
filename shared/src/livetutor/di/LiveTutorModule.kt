package de.franzsw.ststutor.livetutor.di

import de.franzsw.ststutor.livetutor.domain.DefaultProviderRegistry
import de.franzsw.ststutor.livetutor.domain.ProviderRegistry
import de.franzsw.ststutor.livetutor.domain.SpeechToSpeechProvider
import org.koin.dsl.module

val livetutorModule = module {
    single<ProviderRegistry> {
        DefaultProviderRegistry(providers = getAll<SpeechToSpeechProvider>())
    }
}
