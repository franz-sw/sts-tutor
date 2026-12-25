package de.franzsw.ststutor.settings.di

import de.franzsw.ststutor.settings.data.SettingsRepositoryImpl
import de.franzsw.ststutor.settings.domain.SettingsRepository
import de.franzsw.ststutor.settings.presentation.SettingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val settingsModule = module {
    single<SettingsRepository> {
        SettingsRepositoryImpl(
            localDataSource = get(),
            credentialStore = get(),
            providerCatalog = getOrNull(),
        )
    }
    viewModel {
        SettingsViewModel(
            settingsRepository = get(),
            providerCatalog = get(),
            usageRepository = getOrNull(),
            toastManager = get(),
        )
    }
}
