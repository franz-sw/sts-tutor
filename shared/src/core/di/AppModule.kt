package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.livetutor.di.livetutorModule
import de.franzsw.ststutor.settings.di.settingsModule
import de.franzsw.ststutor.settings.domain.SettingsRepository
import de.franzsw.ststutor.vocabulary.di.vocabularyModule
import de.franzsw.ststutor.vocabulary.domain.TargetLanguageProvider
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.koin.dsl.module

val appModule = module {
    includes(settingsModule, livetutorModule, vocabularyModule)
    single<TargetLanguageProvider> {
        val settingsRepository: SettingsRepository = get()
        object : TargetLanguageProvider {
            override val targetLanguage = settingsRepository.settingsState
                .map { it.settings.targetLanguage }
                .distinctUntilChanged()
        }
    }
}
