package de.franzsw.ststutor.vocabulary.data

import de.franzsw.ststutor.vocabulary.domain.VocabularyReinforcementEngine
import de.franzsw.ststutor.vocabulary.domain.VocabularyStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class VocabularyRepositoryImplTest {

    private class FakeVocabularyDao : VocabularyDao {
        private val items = MutableStateFlow<List<VocabularyItemEntity>>(emptyList())
        private val logs = MutableStateFlow<List<VocabularyPracticeLogEntity>>(emptyList())

        override fun observeByTargetLanguage(targetLanguage: String): Flow<List<VocabularyItemEntity>> =
            items.map { list ->
                list.filter { it.targetLanguage == targetLanguage }
                    .sortedWith(
                        compareBy<VocabularyItemEntity>(
                            { if (it.status == VocabularyStatus.ACTIVE_TARGETING.name) 0 else 1 },
                            { it.nextDueAtEpochMs },
                            { -it.createdAtEpochMs },
                        ),
                    )
            }

        override fun observePracticeLogs(vocabularyItemId: String): Flow<List<VocabularyPracticeLogEntity>> =
            logs.map { list ->
                list.filter { it.vocabularyItemId == vocabularyItemId }
                    .sortedByDescending { it.practicedAtEpochMs }
            }

        override suspend fun findByNormalizedTerm(
            normalizedTerm: String,
            targetLanguage: String,
        ): VocabularyItemEntity? = items.value.firstOrNull {
            it.normalizedTerm == normalizedTerm && it.targetLanguage == targetLanguage
        }

        override suspend fun findById(id: String): VocabularyItemEntity? =
            items.value.firstOrNull { it.id == id }

        override suspend fun getActiveTargetingForSession(
            targetLanguage: String,
            limit: Int,
        ): List<VocabularyItemEntity> = items.value
            .filter { it.targetLanguage == targetLanguage && it.status == VocabularyStatus.ACTIVE_TARGETING.name }
            .sortedWith(compareBy({ it.nextDueAtEpochMs }, { it.createdAtEpochMs }))
            .take(limit)

        override suspend fun getDueMaintenanceForSession(
            targetLanguage: String,
            nowEpochMs: Long,
            limit: Int,
        ): List<VocabularyItemEntity> = items.value
            .filter {
                it.targetLanguage == targetLanguage &&
                    it.status == VocabularyStatus.MAINTENANCE.name &&
                    it.nextDueAtEpochMs <= nowEpochMs
            }
            .sortedBy { it.nextDueAtEpochMs }
            .take(limit)

        override suspend fun upsertItem(item: VocabularyItemEntity) {
            items.update { current ->
                current.filterNot { it.id == item.id } + item
            }
        }

        override suspend fun insertPracticeLog(log: VocabularyPracticeLogEntity) {
            logs.update { current ->
                current.filterNot { it.id == log.id } + log
            }
        }

        override suspend fun deleteLogsForItem(vocabularyItemId: String) {
            logs.update { current ->
                current.filterNot { it.vocabularyItemId == vocabularyItemId }
            }
        }

        override suspend fun deleteItemById(id: String) {
            items.update { current ->
                current.filterNot { it.id == id }
            }
            deleteLogsForItem(id)
        }
    }

    private val t0 = Instant.parse("2026-11-01T10:00:00Z")

    private fun createRepo(): Pair<VocabularyRepositoryImpl, FakeVocabularyDao> {
        val dao = FakeVocabularyDao()
        val repo = VocabularyRepositoryImpl(dao, VocabularyReinforcementEngine())
        return repo to dao
    }

    @Test
    fun deduplicatesCaseInsensitivelyPerTargetLanguage() = runTest {
        val (repo, _) = createRepo()

        val first = repo.addUnknownWord("Madrugada", "es", "en", "Early morning", t0)
        val duplicate = repo.addUnknownWord("  madrugada ", "es", "en", "Dawn hours", t0 + 1.hours)
        val otherLang = repo.addUnknownWord("madrugada", "pt", "en", "Dawn in Portuguese", t0 + 2.hours)

        assertEquals(first.id, duplicate.id)
        assertEquals("Dawn hours", duplicate.explanation)

        val spanishWords = repo.observeVocabulary("es").first()
        val portugueseWords = repo.observeVocabulary("pt").first()
        assertEquals(1, spanishWords.size)
        assertEquals(1, portugueseWords.size)
        assertEquals(otherLang.id, portugueseWords.first().id)
    }

    @Test
    fun recordPracticeLogsTimestampsAndTransitionsAtThreeHits() = runTest {
        val (repo, _) = createRepo()
        val added = repo.addUnknownWord("sobremesa", "es", "en", "After-meal chat", t0)

        repo.recordPractice(added.id, "First hit", t0 + 1.hours)
        repo.recordPractice(added.id, "Second hit", t0 + 2.hours)
        val third = repo.recordPractice(added.id, "Third hit", t0 + 3.hours)!!

        assertEquals(VocabularyStatus.MAINTENANCE, third.status)
        assertEquals(3, third.practiceCount)
        assertEquals(3, third.maintenanceIntervalDays)
        assertEquals(t0 + 3.hours + 3.days, third.nextDueAt)

        val logs = repo.observePracticeLogs(added.id).first()
        assertEquals(3, logs.size)
        assertEquals("Third hit", logs.first().contextNote)
    }

    @Test
    fun getWordsForSessionFiltersDueMaintenanceAndRespectsLimits() = runTest {
        val (repo, _) = createRepo()

        // 3 active words
        repo.addUnknownWord("uno", "es", "en", "one", t0)
        repo.addUnknownWord("dos", "es", "en", "two", t0 + 1.hours)
        repo.addUnknownWord("tres", "es", "en", "three", t0 + 2.hours)

        // 2 maintenance words: one due at t0 + 3d, one due at t0 + 10d
        val m1 = repo.addUnknownWord("cuatro", "es", "en", "four", t0)
        repeat(3) { idx -> repo.recordPractice(m1.id, now = t0 + (idx + 1).hours) } // due at t0 + 3h + 3d

        val m2 = repo.addUnknownWord("cinco", "es", "en", "five", t0 + 5.days)
        repeat(3) { idx -> repo.recordPractice(m2.id, now = t0 + 5.days + (idx + 1).hours) } // due at t0 + 8d + 3h

        val sessionNow = t0 + 4.days
        val session = repo.getWordsForSession(
            targetLanguage = "es",
            now = sessionNow,
            activeLimit = 2,
            maintenanceDueLimit = 3,
        )

        assertEquals(2, session.activeTargeting.size)
        assertEquals(1, session.maintenanceDue.size)
        assertEquals("cuatro", session.maintenanceDue.first().term)
    }

    @Test
    fun resetAndDeleteWordUpdateStorageAndLogs() = runTest {
        val (repo, _) = createRepo()
        val item = repo.addUnknownWord("madrugada", "es", "en", "Early morning", t0)
        repeat(3) { idx -> repo.recordPractice(item.id, "note $idx", t0 + (idx + 1).hours) }

        val reset = repo.resetWord(item.id, now = t0 + 2.days)!!
        assertEquals(VocabularyStatus.ACTIVE_TARGETING, reset.status)
        assertEquals(0, reset.practiceCount)
        assertNull(reset.lastPracticedAt)
        assertEquals(0, repo.observePracticeLogs(item.id).first().size)

        repo.deleteWord(item.id)
        assertEquals(0, repo.observeVocabulary("es").first().size)
    }
}
