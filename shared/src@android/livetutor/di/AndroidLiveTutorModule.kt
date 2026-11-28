package de.franzsw.ststutor.livetutor.di

import de.franzsw.ststutor.livetutor.data.AndroidAudioController
import de.franzsw.ststutor.livetutor.data.AndroidAudioPermissionChecker
import de.franzsw.ststutor.livetutor.domain.AudioController
import de.franzsw.ststutor.livetutor.domain.AudioPermissionChecker
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val androidLiveTutorModule = module {
    singleOf(::AndroidAudioPermissionChecker) bind AudioPermissionChecker::class
    singleOf(::AndroidAudioController) bind AudioController::class
}
