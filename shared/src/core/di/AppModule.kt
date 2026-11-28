package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.livetutor.di.livetutorModule
import de.franzsw.ststutor.settings.di.settingsModule
import org.koin.dsl.module

val appModule = module {
    includes(settingsModule, livetutorModule)
}
