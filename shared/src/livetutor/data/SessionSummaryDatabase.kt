package de.franzsw.ststutor.livetutor.data

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor

@Database(
    entities = [SessionSummaryEntity::class],
    version = 1,
)
@ConstructedBy(SessionSummaryDatabaseConstructor::class)
abstract class SessionSummaryDatabase : RoomDatabase() {
    abstract fun sessionSummaryDao(): SessionSummaryDao
}

@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object SessionSummaryDatabaseConstructor : RoomDatabaseConstructor<SessionSummaryDatabase> {
    override fun initialize(): SessionSummaryDatabase
}
