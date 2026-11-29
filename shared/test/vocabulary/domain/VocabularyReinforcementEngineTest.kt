package de.franzsw.ststutor.vocabulary.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class VocabularyReinforcementEngineTest {

    private val engine = VocabularyReinforcementEngine()
    private val t0 = Instant.parse("2026-11-01T10:00:00Z")

    @Test
    fun newUnknownWordInitializesInActiveTargeting() {
        val item = engine.addUnknownWord(
            existing = null,
            term = "  sobremesa ",
            targetLanguage = "es",
            userLanguage = "en",
            explanation = "Time spent chatting after a meal",
            now = t0,
            idGenerator = { "id-1" },
        )

        assertEquals("id-1", item.id)
        assertEquals("sobremesa", item.term)
        assertEquals("sobremesa", item.normalizedTerm)
        assertEquals(VocabularyStatus.ACTIVE_TARGETING, item.status)
        assertEquals(0, item.practiceCount)
        assertEquals(0, item.maintenanceIntervalDays)
        assertEquals(t0, item.createdAt)
        assertNull(item.lastPracticedAt)
        assertEquals(t0, item.nextDueAt)
    }

    @Test
    fun reAddingActiveWordPreservesProgressAndUpdatesNonBlankExplanation() {
        val existing = engine.addUnknownWord(
            existing = null,
            term = "Madrugada",
            targetLanguage = "es",
            userLanguage = "en",
            explanation = "Early morning",
            now = t0,
            idGenerator = { "id-1" },
        ).copy(practiceCount = 2)

        val updated = engine.addUnknownWord(
            existing = existing,
            term = "  madrugada ",
            targetLanguage = "es",
            userLanguage = "en",
            explanation = "Hours between midnight and dawn",
            now = t0 + 2.hours,
        )

        assertEquals("id-1", updated.id)
        assertEquals(VocabularyStatus.ACTIVE_TARGETING, updated.status)
        assertEquals(2, updated.practiceCount)
        assertEquals("Hours between midnight and dawn", updated.explanation)

        val blankExplanationUpdate = engine.addUnknownWord(
            existing = updated,
            term = "madrugada",
            targetLanguage = "es",
            userLanguage = "en",
            explanation = "   ",
            now = t0 + 3.hours,
        )
        assertEquals("Hours between midnight and dawn", blankExplanationUpdate.explanation)
    }

    @Test
    fun reAddingMaintenanceWordReactivatesToActiveTargeting() {
        val maintenanceItem = engine.addUnknownWord(
            existing = null,
            term = "sobremesa",
            targetLanguage = "es",
            userLanguage = "en",
            explanation = "After-meal conversation",
            now = t0,
            idGenerator = { "id-1" },
        ).copy(
            status = VocabularyStatus.MAINTENANCE,
            practiceCount = 4,
            maintenanceIntervalDays = 7,
            lastPracticedAt = t0 + 3.days,
            nextDueAt = t0 + 10.days,
        )

        val t5 = t0 + 5.days
        val reactivated = engine.addUnknownWord(
            existing = maintenanceItem,
            term = "Sobremesa",
            targetLanguage = "es",
            userLanguage = "en",
            explanation = "Relaxing table talk after eating",
            now = t5,
        )

        assertEquals(VocabularyStatus.ACTIVE_TARGETING, reactivated.status)
        assertEquals(0, reactivated.practiceCount)
        assertEquals(0, reactivated.maintenanceIntervalDays)
        assertEquals(t5, reactivated.nextDueAt)
        assertEquals("Relaxing table talk after eating", reactivated.explanation)
    }

    @Test
    fun threePracticeHitsTransitionToMaintenanceWithThreeDayCooldown() {
        var item = engine.addUnknownWord(
            existing = null,
            term = "madrugada",
            targetLanguage = "es",
            userLanguage = "en",
            explanation = "Early morning",
            now = t0,
            idGenerator = { "id-1" },
        )

        val t1 = t0 + 1.hours
        val hit1 = engine.recordPractice(item, now = t1, contextNote = "First mention", logIdGenerator = { "log-1" })
        item = hit1.updatedItem
        assertEquals(1, item.practiceCount)
        assertEquals(VocabularyStatus.ACTIVE_TARGETING, item.status)
        assertEquals(t1, item.lastPracticedAt)
        assertEquals("log-1", hit1.log.id)
        assertEquals("id-1", hit1.log.vocabularyItemId)
        assertEquals(t1, hit1.log.practicedAt)
        assertEquals("First mention", hit1.log.contextNote)

        val t2 = t0 + 2.hours
        val hit2 = engine.recordPractice(item, now = t2, logIdGenerator = { "log-2" })
        item = hit2.updatedItem
        assertEquals(2, item.practiceCount)
        assertEquals(VocabularyStatus.ACTIVE_TARGETING, item.status)
        assertEquals(t2, item.lastPracticedAt)

        val t3 = t0 + 3.hours
        val hit3 = engine.recordPractice(item, now = t3, contextNote = "Cafe roleplay", logIdGenerator = { "log-3" })
        item = hit3.updatedItem
        assertEquals(3, item.practiceCount)
        assertEquals(VocabularyStatus.MAINTENANCE, item.status)
        assertEquals(3, item.maintenanceIntervalDays)
        assertEquals(t3, item.lastPracticedAt)
        assertEquals(t3 + 3.days, item.nextDueAt)
    }

    @Test
    fun maintenancePracticeProgressesCooldownIntervalsAndCapsAtThirtyDays() {
        var item = engine.addUnknownWord(
            existing = null,
            term = "sobremesa",
            targetLanguage = "es",
            userLanguage = "en",
            explanation = "After-meal chat",
            now = t0,
            idGenerator = { "id-1" },
        ).copy(
            status = VocabularyStatus.MAINTENANCE,
            practiceCount = 3,
            maintenanceIntervalDays = 3,
            lastPracticedAt = t0,
            nextDueAt = t0 + 3.days,
        )

        val t4 = t0 + 3.days
        item = engine.recordPractice(item, now = t4).updatedItem
        assertEquals(4, item.practiceCount)
        assertEquals(7, item.maintenanceIntervalDays)
        assertEquals(t4 + 7.days, item.nextDueAt)

        val t5 = t4 + 7.days
        item = engine.recordPractice(item, now = t5).updatedItem
        assertEquals(5, item.practiceCount)
        assertEquals(14, item.maintenanceIntervalDays)
        assertEquals(t5 + 14.days, item.nextDueAt)

        val t6 = t5 + 14.days
        item = engine.recordPractice(item, now = t6).updatedItem
        assertEquals(6, item.practiceCount)
        assertEquals(30, item.maintenanceIntervalDays)
        assertEquals(t6 + 30.days, item.nextDueAt)

        val t7 = t6 + 30.days
        item = engine.recordPractice(item, now = t7).updatedItem
        assertEquals(7, item.practiceCount)
        assertEquals(30, item.maintenanceIntervalDays)
        assertEquals(t7 + 30.days, item.nextDueAt)
    }

    @Test
    fun resetWordClearsProgressAndReturnsToActiveTargeting() {
        val item = engine.addUnknownWord(
            existing = null,
            term = "madrugada",
            targetLanguage = "es",
            userLanguage = "en",
            explanation = "Early morning",
            now = t0,
            idGenerator = { "id-1" },
        ).copy(
            status = VocabularyStatus.MAINTENANCE,
            practiceCount = 5,
            maintenanceIntervalDays = 14,
            lastPracticedAt = t0 + 10.days,
            nextDueAt = t0 + 24.days,
        )

        val tReset = t0 + 12.days
        val reset = engine.resetWord(item, now = tReset)

        assertEquals(VocabularyStatus.ACTIVE_TARGETING, reset.status)
        assertEquals(0, reset.practiceCount)
        assertEquals(0, reset.maintenanceIntervalDays)
        assertNull(reset.lastPracticedAt)
        assertEquals(tReset, reset.nextDueAt)
    }
}
