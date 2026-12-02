package de.franzsw.ststutor.settings.di

import de.franzsw.ststutor.settings.data.AndroidSecureCredentialStore
import de.franzsw.ststutor.settings.data.AndroidSettingsLocalDataSource
import de.franzsw.ststutor.settings.data.SettingsLocalDataSource
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val androidSettingsModule = module {
    single<SettingsLocalDataSource> { AndroidSettingsLocalDataSource(context = get()) }
    singleOf(::AndroidSecureCredentialStore) bind SecureCredentialStore::class
}
