package de.franzsw.ststutor.livetutor.domain

data class SessionSummaryContent(
    val topic: String,
    val summary: String,
)

interface SessionSummarizer {
    suspend fun summarize(
        transcript: List<TranscriptTurn>,
        targetLanguage: String,
        providerId: String,
        modelName: String,
        apiKey: String,
        summarizationSystemPrompt: String = "",
    ): Result<SessionSummaryContent>
}
