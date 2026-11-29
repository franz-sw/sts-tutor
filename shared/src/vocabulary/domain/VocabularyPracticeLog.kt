package de.franzsw.ststutor.vocabulary.domain

import kotlin.time.Instant

data class VocabularyPracticeLog(
    val id: String,
    val vocabularyItemId: String,
    val practicedAt: Instant,
    val contextNote: String? = null,
)
