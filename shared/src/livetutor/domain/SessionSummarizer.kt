package de.franzsw.ststutor.livetutor.domain

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.core.usage.domain.UsageMetrics

data class SessionSummaryContent(
    val topic: String,
    val summary: String,
    val usage: UsageMetrics? = null,
)

interface SessionSummarizer {
    suspend fun summarize(
        transcript: List<TranscriptTurn>,
        targetLanguage: String,
        providerId: String,
        modelName: String,
        apiKey: String,
        summarizationSystemPrompt: String = "",
        reasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
    ): Result<SessionSummaryContent>
}
