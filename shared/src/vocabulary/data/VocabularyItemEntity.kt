package de.franzsw.ststutor.vocabulary.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "vocabulary_items",
    indices = [
        Index(value = ["normalizedTerm", "targetLanguage"], unique = true),
        Index(value = ["targetLanguage", "status", "nextDueAtEpochMs"]),
    ],
)
data class VocabularyItemEntity(
    @PrimaryKey
    val id: String,
    val term: String,
    val normalizedTerm: String,
    val targetLanguage: String,
    val userLanguage: String,
    val explanation: String,
    val status: String,
    val practiceCount: Int,
    val maintenanceIntervalDays: Int,
    val createdAtEpochMs: Long,
    val lastPracticedAtEpochMs: Long?,
    val nextDueAtEpochMs: Long,
)
