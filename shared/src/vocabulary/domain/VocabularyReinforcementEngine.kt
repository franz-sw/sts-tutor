package de.franzsw.ststutor.vocabulary.domain

import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class VocabularyReinforcementEngine {

    data class PracticeResult(
        val updatedItem: VocabularyItem,
        val log: VocabularyPracticeLog,
    )

    fun normalizeTerm(term: String): String = term.trim().lowercase()

    fun addUnknownWord(
        existing: VocabularyItem?,
        term: String,
        targetLanguage: String,
        userLanguage: String,
        explanation: String,
        now: Instant,
        idGenerator: () -> String = { generateId() },
    ): VocabularyItem {
        val trimmedTerm = term.trim()
        val normalized = normalizeTerm(trimmedTerm)
        val trimmedExplanation = explanation.trim()

        if (existing == null) {
            return VocabularyItem(
                id = idGenerator(),
                term = trimmedTerm,
                normalizedTerm = normalized,
                targetLanguage = targetLanguage.trim(),
                userLanguage = userLanguage.trim(),
                explanation = trimmedExplanation,
                status = VocabularyStatus.ACTIVE_TARGETING,
                practiceCount = 0,
                maintenanceIntervalDays = 0,
                createdAt = now,
                lastPracticedAt = null,
                nextDueAt = now,
            )
        }

        val updatedExplanation = if (trimmedExplanation.isNotBlank()) {
            trimmedExplanation
        } else {
            existing.explanation
        }

        return when (existing.status) {
            VocabularyStatus.ACTIVE_TARGETING -> existing.copy(
                explanation = updatedExplanation,
            )

            VocabularyStatus.MAINTENANCE -> existing.copy(
                explanation = updatedExplanation,
                status = VocabularyStatus.ACTIVE_TARGETING,
                practiceCount = 0,
                maintenanceIntervalDays = 0,
                nextDueAt = now,
            )
        }
    }

    fun recordPractice(
        item: VocabularyItem,
        now: Instant,
        contextNote: String? = null,
        logIdGenerator: () -> String = { generateId() },
    ): PracticeResult {
        val log = VocabularyPracticeLog(
            id = logIdGenerator(),
            vocabularyItemId = item.id,
            practicedAt = now,
            contextNote = contextNote?.trim()?.takeIf { it.isNotEmpty() },
        )

        val newCount = item.practiceCount + 1
        val updatedItem = when (item.status) {
            VocabularyStatus.ACTIVE_TARGETING -> {
                if (newCount < ACTIVE_TARGETING_TARGET_COUNT) {
                    item.copy(
                        practiceCount = newCount,
                        lastPracticedAt = now,
                        nextDueAt = now,
                    )
                } else {
                    val initialInterval = MAINTENANCE_INTERVALS_DAYS.first()
                    item.copy(
                        status = VocabularyStatus.MAINTENANCE,
                        practiceCount = newCount,
                        maintenanceIntervalDays = initialInterval,
                        lastPracticedAt = now,
                        nextDueAt = now + initialInterval.days,
                    )
                }
            }

            VocabularyStatus.MAINTENANCE -> {
                val nextInterval = nextMaintenanceInterval(item.maintenanceIntervalDays)
                item.copy(
                    practiceCount = newCount,
                    maintenanceIntervalDays = nextInterval,
                    lastPracticedAt = now,
                    nextDueAt = now + nextInterval.days,
                )
            }
        }

        return PracticeResult(updatedItem = updatedItem, log = log)
    }

    fun resetWord(
        item: VocabularyItem,
        now: Instant,
    ): VocabularyItem = item.copy(
        status = VocabularyStatus.ACTIVE_TARGETING,
        practiceCount = 0,
        maintenanceIntervalDays = 0,
        lastPracticedAt = null,
        nextDueAt = now,
    )

    private fun nextMaintenanceInterval(currentIntervalDays: Int): Int {
        val next = MAINTENANCE_INTERVALS_DAYS.firstOrNull { it > currentIntervalDays }
        return next ?: MAINTENANCE_INTERVALS_DAYS.last()
    }

    companion object {
        const val ACTIVE_TARGETING_TARGET_COUNT = 3
        val MAINTENANCE_INTERVALS_DAYS = listOf(3, 7, 14, 30)

        @OptIn(ExperimentalUuidApi::class)
        private fun generateId(): String = Uuid.random().toString()
    }
}
