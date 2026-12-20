package de.franzsw.ststutor.livetutor.domain

data class SessionSummary(
    val id: String,
    val targetLanguage: String,
    val topic: String,
    val summary: String,
    val createdAtEpochMs: Long,
)

data class TranscriptTurn(
    val role: TranscriptRole,
    val text: String,
)
