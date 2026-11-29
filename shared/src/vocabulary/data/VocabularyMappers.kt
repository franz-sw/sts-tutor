package de.franzsw.ststutor.vocabulary.data

import de.franzsw.ststutor.vocabulary.domain.VocabularyItem
import de.franzsw.ststutor.vocabulary.domain.VocabularyPracticeLog
import de.franzsw.ststutor.vocabulary.domain.VocabularyStatus
import kotlin.time.Instant

fun VocabularyItemEntity.toDomain(): VocabularyItem = VocabularyItem(
    id = id,
    term = term,
    normalizedTerm = normalizedTerm,
    targetLanguage = targetLanguage,
    userLanguage = userLanguage,
    explanation = explanation,
    status = VocabularyStatus.valueOf(status),
    practiceCount = practiceCount,
    maintenanceIntervalDays = maintenanceIntervalDays,
    createdAt = Instant.fromEpochMilliseconds(createdAtEpochMs),
    lastPracticedAt = lastPracticedAtEpochMs?.let(Instant::fromEpochMilliseconds),
    nextDueAt = Instant.fromEpochMilliseconds(nextDueAtEpochMs),
)

fun VocabularyItem.toEntity(): VocabularyItemEntity = VocabularyItemEntity(
    id = id,
    term = term,
    normalizedTerm = normalizedTerm,
    targetLanguage = targetLanguage,
    userLanguage = userLanguage,
    explanation = explanation,
    status = status.name,
    practiceCount = practiceCount,
    maintenanceIntervalDays = maintenanceIntervalDays,
    createdAtEpochMs = createdAt.toEpochMilliseconds(),
    lastPracticedAtEpochMs = lastPracticedAt?.toEpochMilliseconds(),
    nextDueAtEpochMs = nextDueAt.toEpochMilliseconds(),
)

fun VocabularyPracticeLogEntity.toDomain(): VocabularyPracticeLog = VocabularyPracticeLog(
    id = id,
    vocabularyItemId = vocabularyItemId,
    practicedAt = Instant.fromEpochMilliseconds(practicedAtEpochMs),
    contextNote = contextNote,
)

fun VocabularyPracticeLog.toEntity(): VocabularyPracticeLogEntity = VocabularyPracticeLogEntity(
    id = id,
    vocabularyItemId = vocabularyItemId,
    practicedAtEpochMs = practicedAt.toEpochMilliseconds(),
    contextNote = contextNote,
)
