package de.franzsw.ststutor.vocabulary.domain

import kotlin.time.Instant

data class VocabularyItem(
    val id: String,
    val term: String,
    val normalizedTerm: String,
    val targetLanguage: String,
    val userLanguage: String,
    val explanation: String,
    val status: VocabularyStatus,
    val practiceCount: Int,
    val maintenanceIntervalDays: Int,
    val createdAt: Instant,
    val lastPracticedAt: Instant?,
    val nextDueAt: Instant,
)
