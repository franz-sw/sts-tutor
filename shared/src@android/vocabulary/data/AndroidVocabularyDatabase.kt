package de.franzsw.ststutor.vocabulary.data

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

fun createVocabularyDatabase(context: Context): VocabularyDatabase {
    val dbFile = context.applicationContext.getDatabasePath("vocabulary.db")
    return Room.databaseBuilder<VocabularyDatabase>(
        context = context.applicationContext,
        name = dbFile.absolutePath,
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
