package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.core.usage.data.AndroidUsageRepository
import de.franzsw.ststutor.core.usage.domain.UsageRepository
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val androidCoreModule = module {
    single<UsageRepository> {
        AndroidUsageRepository(context = androidContext())
    }
}
