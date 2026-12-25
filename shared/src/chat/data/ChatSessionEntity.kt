package de.franzsw.ststutor.chat.data

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

@Entity(
    tableName = "chat_sessions",
    indices = [
        Index(value = ["updatedAtEpochMs"]),
    ],
)
data class ChatSessionEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val targetLanguage: String,
    val includeVocabulary: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)
