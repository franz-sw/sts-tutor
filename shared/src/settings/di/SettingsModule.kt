package de.franzsw.ststutor.settings.di

import de.franzsw.ststutor.settings.data.SettingsRepositoryImpl
import de.franzsw.ststutor.settings.domain.SettingsRepository
import de.franzsw.ststutor.settings.presentation.SettingsViewModel
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.bind
import org.koin.dsl.module

val settingsModule = module {
    singleOf(::SettingsRepositoryImpl) bind SettingsRepository::class
    viewModelOf(::SettingsViewModel)
}
