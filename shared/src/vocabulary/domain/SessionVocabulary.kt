package de.franzsw.ststutor.vocabulary.domain

data class SessionVocabulary(
    val activeTargeting: List<VocabularyItem>,
    val maintenanceDue: List<VocabularyItem>,
)
