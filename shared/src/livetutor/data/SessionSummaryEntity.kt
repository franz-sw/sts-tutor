package de.franzsw.ststutor.livetutor.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "session_summaries",
    indices = [
        Index(value = ["targetLanguage", "createdAtEpochMs"]),
        Index(value = ["createdAtEpochMs"]),
    ],
)
data class SessionSummaryEntity(
    @PrimaryKey
    val id: String,
    val targetLanguage: String,
    val topic: String,
    val summary: String,
    val createdAtEpochMs: Long,
)
