package de.franzsw.ststutor.chat.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

fun createChatDatabase(context: Context): ChatDatabase {
    val dbFile = context.applicationContext.getDatabasePath("chat.db")
    return Room.databaseBuilder<ChatDatabase>(
        context = context.applicationContext,
        name = dbFile.absolutePath,
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
