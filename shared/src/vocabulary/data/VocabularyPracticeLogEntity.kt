package de.franzsw.ststutor.vocabulary.data

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "vocabulary_practice_logs",
    foreignKeys = [
        ForeignKey(
            entity = VocabularyItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["vocabularyItemId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["vocabularyItemId", "practicedAtEpochMs"]),
    ],
)
data class VocabularyPracticeLogEntity(
    @PrimaryKey
    val id: String,
    val vocabularyItemId: String,
    val practicedAtEpochMs: Long,
    val contextNote: String?,
)
