package de.franzsw.ststutor.livetutor.di

import de.franzsw.ststutor.livetutor.data.AndroidAudioController
import de.franzsw.ststutor.livetutor.data.AndroidAudioPermissionChecker
import de.franzsw.ststutor.livetutor.data.SessionSummaryDao
import de.franzsw.ststutor.livetutor.data.SessionSummaryDatabase
import de.franzsw.ststutor.livetutor.data.createSessionSummaryDatabase
import de.franzsw.ststutor.livetutor.domain.AudioController
import de.franzsw.ststutor.livetutor.domain.AudioPermissionChecker
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import org.koin.dsl.module

val androidLiveTutorModule = module {
    single<HttpClientEngine> { OkHttp.create() }
    singleOf(::AndroidAudioPermissionChecker) bind AudioPermissionChecker::class
    singleOf(::AndroidAudioController) bind AudioController::class
    single<SessionSummaryDatabase> { createSessionSummaryDatabase(androidContext()) }
    single<SessionSummaryDao> { get<SessionSummaryDatabase>().sessionSummaryDao() }
}
