package de.franzsw.ststutor.livetutor.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

fun createSessionSummaryDatabase(context: Context): SessionSummaryDatabase {
    val dbFile = context.applicationContext.getDatabasePath("session_summaries.db")
    return Room.databaseBuilder<SessionSummaryDatabase>(
        context = context.applicationContext,
        name = dbFile.absolutePath,
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
