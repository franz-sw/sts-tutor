package de.franzsw.ststutor.settings.domain

import kotlinx.serialization.Serializable

@Serializable
data class PromptHistoryEntry(
    val id: String,
    val text: String,
    val savedAtEpochMs: Long,
)
