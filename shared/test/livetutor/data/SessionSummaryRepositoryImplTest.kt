package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.livetutor.domain.SessionSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SessionSummaryRepositoryImplTest {

    private class FakeSessionSummaryDao : SessionSummaryDao {
        private val items = MutableStateFlow<List<SessionSummaryEntity>>(emptyList())

        override fun observeByTargetLanguage(targetLanguage: String): Flow<List<SessionSummaryEntity>> =
            items.map { list ->
                list.filter { it.targetLanguage == targetLanguage }
                    .sortedByDescending { it.createdAtEpochMs }
            }

        override suspend fun insert(entity: SessionSummaryEntity) {
            items.update { current ->
                current.filterNot { it.id == entity.id } + entity
            }
        }

        override suspend fun deleteById(id: String) {
            items.update { current -> current.filterNot { it.id == id } }
        }

        override suspend fun deleteAllByTargetLanguage(targetLanguage: String) {
            items.update { current -> current.filterNot { it.targetLanguage == targetLanguage } }
        }

        override suspend fun pruneOlderThanNewest(maxCount: Int) {
            items.update { current ->
                current.sortedByDescending { it.createdAtEpochMs }.take(maxCount)
            }
        }

        fun allCount(): Int = items.value.size
    }

    @Test
    fun saving51stSummaryPrunesOldestAcrossAllLanguages() = runTest {
        val dao = FakeSessionSummaryDao()
        val repository = SessionSummaryRepositoryImpl(dao)

        for (index in 1..51) {
            repository.save(
                SessionSummary(
                    id = "summary-$index",
                    targetLanguage = if (index % 2 == 0) "hu" else "es",
                    topic = "Topic $index",
                    summary = "Summary $index",
                    createdAtEpochMs = index * 1_000L,
                ),
            )
        }

        assertEquals(50, dao.allCount())
        val spanishSummaries = repository.observeByTargetLanguage("es").first()
        val hungarianSummaries = repository.observeByTargetLanguage("hu").first()

        // summary-1 (es, timestamp 1000) should have been pruned; summary-3..51 remain
        assertEquals(false, spanishSummaries.any { it.id == "summary-1" })
        assertEquals("summary-51", spanishSummaries.first().id)
        assertEquals("summary-50", hungarianSummaries.first().id)
        assertEquals(50, spanishSummaries.size + hungarianSummaries.size)
    }

    @Test
    fun observeByTargetLanguageFiltersAndOrdersNewestFirst() = runTest {
        val dao = FakeSessionSummaryDao()
        val repository = SessionSummaryRepositoryImpl(dao)

        repository.save(
            SessionSummary(
                id = "hu-old",
                targetLanguage = "hu",
                topic = "Old HU",
                summary = "Old summary",
                createdAtEpochMs = 1_000L,
            ),
        )
        repository.save(
            SessionSummary(
                id = "es-1",
                targetLanguage = "es",
                topic = "ES topic",
                summary = "ES summary",
                createdAtEpochMs = 2_000L,
            ),
        )
        repository.save(
            SessionSummary(
                id = "hu-new",
                targetLanguage = "hu",
                topic = "New HU",
                summary = "New summary",
                createdAtEpochMs = 3_000L,
            ),
        )

        val huResults = repository.observeByTargetLanguage("hu").first()
        assertEquals(listOf("hu-new", "hu-old"), huResults.map { it.id })

        val esResults = repository.observeByTargetLanguage("es").first()
        assertEquals(listOf("es-1"), esResults.map { it.id })
    }

    @Test
    fun deleteByIdAndDeleteAllByTargetLanguageRemoveOnlyTargetedSummaries() = runTest {
        val dao = FakeSessionSummaryDao()
        val repository = SessionSummaryRepositoryImpl(dao)

        repository.save(SessionSummary("de-1", "de", "T1", "S1", 1_000L))
        repository.save(SessionSummary("de-2", "de", "T2", "S2", 2_000L))
        repository.save(SessionSummary("es-1", "es", "T3", "S3", 3_000L))

        repository.deleteById("de-1")
        assertEquals(listOf("de-2"), repository.observeByTargetLanguage("de").first().map { it.id })
        assertEquals(listOf("es-1"), repository.observeByTargetLanguage("es").first().map { it.id })

        repository.deleteAllByTargetLanguage("de")
        assertEquals(emptyList(), repository.observeByTargetLanguage("de").first())
        assertEquals(listOf("es-1"), repository.observeByTargetLanguage("es").first().map { it.id })
    }
}
