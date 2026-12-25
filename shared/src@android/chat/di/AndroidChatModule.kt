package de.franzsw.ststutor.chat.di

import de.franzsw.ststutor.chat.data.AndroidChatAudioPlayer
import de.franzsw.ststutor.chat.data.AndroidChatAudioRecorder
import de.franzsw.ststutor.chat.data.AndroidChatAudioStorage
import de.franzsw.ststutor.chat.data.ChatDao
import de.franzsw.ststutor.chat.data.ChatDatabase
import de.franzsw.ststutor.chat.data.createChatDatabase
import de.franzsw.ststutor.chat.domain.ChatAudioPlayer
import de.franzsw.ststutor.chat.domain.ChatAudioRecorder
import de.franzsw.ststutor.chat.domain.ChatAudioStorage
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val androidChatModule = module {
    single<ChatDatabase> { createChatDatabase(androidContext()) }
    single<ChatDao> { get<ChatDatabase>().chatDao() }
    single<ChatAudioStorage> { AndroidChatAudioStorage(androidContext()) }
    single<ChatAudioRecorder> { AndroidChatAudioRecorder(androidContext()) }
    single<ChatAudioPlayer> { AndroidChatAudioPlayer() }
}
