package de.franzsw.ststutor.settings.di

import de.franzsw.ststutor.settings.data.AndroidSecureCredentialStore
import de.franzsw.ststutor.settings.data.AndroidSettingsLocalDataSource
import de.franzsw.ststutor.settings.data.SettingsLocalDataSource
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val androidSettingsModule = module {
    singleOf(::AndroidSettingsLocalDataSource) bind SettingsLocalDataSource::class
    singleOf(::AndroidSecureCredentialStore) bind SecureCredentialStore::class
}
