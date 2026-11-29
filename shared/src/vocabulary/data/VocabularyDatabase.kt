package de.franzsw.ststutor.vocabulary.data

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor

@Database(
    entities = [VocabularyItemEntity::class, VocabularyPracticeLogEntity::class],
    version = 1,
)
@ConstructedBy(VocabularyDatabaseConstructor::class)
abstract class VocabularyDatabase : RoomDatabase() {
    abstract fun vocabularyDao(): VocabularyDao
}

@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object VocabularyDatabaseConstructor : RoomDatabaseConstructor<VocabularyDatabase> {
    override fun initialize(): VocabularyDatabase
}
