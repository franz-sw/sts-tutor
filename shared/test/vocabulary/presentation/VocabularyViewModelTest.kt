package de.franzsw.ststutor.vocabulary.presentation

import de.franzsw.ststutor.vocabulary.domain.SessionVocabulary
import de.franzsw.ststutor.vocabulary.domain.TargetLanguageProvider
import de.franzsw.ststutor.vocabulary.domain.VocabularyItem
import de.franzsw.ststutor.vocabulary.domain.VocabularyPracticeLog
import de.franzsw.ststutor.vocabulary.domain.VocabularyReinforcementEngine
import de.franzsw.ststutor.vocabulary.domain.VocabularyRepository
import de.franzsw.ststutor.vocabulary.domain.VocabularyStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class VocabularyViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val t0 = Instant.parse("2026-11-01T10:00:00Z")

    private class FakeTargetLanguageProvider(initial: String = "es") : TargetLanguageProvider {
        val languageFlow = MutableStateFlow(initial)
        override val targetLanguage: Flow<String> = languageFlow
    }

    private class FakeVocabularyRepository(
        initialItems: List<VocabularyItem> = emptyList(),
    ) : VocabularyRepository {
        private val engine = VocabularyReinforcementEngine()
        private val items = MutableStateFlow(initialItems)

        override fun observeVocabulary(targetLanguage: String): Flow<List<VocabularyItem>> =
            items.map { list -> list.filter { it.targetLanguage == targetLanguage } }

        override fun observePracticeLogs(vocabularyItemId: String): Flow<List<VocabularyPracticeLog>> =
            MutableStateFlow(emptyList())

        override suspend fun getWordsForSession(
            targetLanguage: String,
            now: Instant,
            activeLimit: Int,
            maintenanceDueLimit: Int,
        ): SessionVocabulary = SessionVocabulary(emptyList(), emptyList())

        override suspend fun addUnknownWord(
            term: String,
            targetLanguage: String,
            userLanguage: String,
            explanation: String,
            now: Instant,
        ): VocabularyItem {
            val created = engine.addUnknownWord(null, term, targetLanguage, userLanguage, explanation, now)
            items.update { it + created }
            return created
        }

        override suspend fun recordPractice(
            vocabularyItemId: String,
            contextNote: String?,
            now: Instant,
        ): VocabularyItem? = null

        override suspend fun resetWord(
            vocabularyItemId: String,
            now: Instant,
        ): VocabularyItem? {
            var updated: VocabularyItem? = null
            items.update { list ->
                list.map { item ->
                    if (item.id == vocabularyItemId) {
                        engine.resetWord(item, now).also { updated = it }
                    } else {
                        item
                    }
                }
            }
            return updated
        }

        override suspend fun deleteWord(vocabularyItemId: String) {
            items.update { list -> list.filterNot { it.id == vocabularyItemId } }
        }
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleActiveItem() = VocabularyItem(
        id = "active-1",
        term = "madrugada",
        normalizedTerm = "madrugada",
        targetLanguage = "es",
        userLanguage = "en",
        explanation = "Early morning hours",
        status = VocabularyStatus.ACTIVE_TARGETING,
        practiceCount = 2,
        maintenanceIntervalDays = 0,
        createdAt = t0,
        lastPracticedAt = t0,
        nextDueAt = t0,
    )

    private fun sampleMaintenanceItem() = VocabularyItem(
        id = "maint-1",
        term = "sobremesa",
        normalizedTerm = "sobremesa",
        targetLanguage = "es",
        userLanguage = "en",
        explanation = "Chatting after a meal",
        status = VocabularyStatus.MAINTENANCE,
        practiceCount = 3,
        maintenanceIntervalDays = 3,
        createdAt = t0,
        lastPracticedAt = t0,
        nextDueAt = t0 + 3.days,
    )

    @Test
    fun initialLoadPopulatesItemsAndCountsAndFiltersCorrectly() = runTest {
        val provider = FakeTargetLanguageProvider("es")
        val repository = FakeVocabularyRepository(listOf(sampleActiveItem(), sampleMaintenanceItem()))
        val viewModel = VocabularyViewModel(provider, repository)

        val initial = viewModel.uiState.value
        assertFalse(initial.isLoading)
        assertEquals("es", initial.targetLanguage)
        assertEquals(2, initial.filteredItems.size)
        assertEquals(1, initial.activeCount)
        assertEquals(1, initial.maintenanceCount)

        viewModel.onAction(VocabularyAction.SelectFilter(VocabularyFilter.ACTIVE_TARGETING))
        assertEquals(1, viewModel.uiState.value.filteredItems.size)
        assertEquals("active-1", viewModel.uiState.value.filteredItems.first().id)

        viewModel.onAction(VocabularyAction.SelectFilter(VocabularyFilter.MAINTENANCE))
        assertEquals(1, viewModel.uiState.value.filteredItems.size)
        assertEquals("maint-1", viewModel.uiState.value.filteredItems.first().id)
    }

    @Test
    fun resetWordUpdatesItemBackToActiveTargeting() = runTest {
        val provider = FakeTargetLanguageProvider("es")
        val repository = FakeVocabularyRepository(listOf(sampleMaintenanceItem()))
        val viewModel = VocabularyViewModel(provider, repository)

        viewModel.onAction(VocabularyAction.ResetItem("maint-1"))

        val item = viewModel.uiState.value.allItems.single()
        assertEquals(VocabularyStatus.ACTIVE_TARGETING, item.status)
        assertEquals(0, item.practiceCount)
    }

    @Test
    fun deleteConfirmationFlowRemovesItemWhenConfirmed() = runTest {
        val active = sampleActiveItem()
        val provider = FakeTargetLanguageProvider("es")
        val repository = FakeVocabularyRepository(listOf(active))
        val viewModel = VocabularyViewModel(provider, repository)

        viewModel.onAction(VocabularyAction.RequestDeleteItem(active))
        assertNotNull(viewModel.uiState.value.itemPendingDelete)

        viewModel.onAction(VocabularyAction.DismissDeleteDialog)
        assertNull(viewModel.uiState.value.itemPendingDelete)
        assertEquals(1, viewModel.uiState.value.allItems.size)

        viewModel.onAction(VocabularyAction.RequestDeleteItem(active))
        viewModel.onAction(VocabularyAction.ConfirmDeleteItem)
        assertNull(viewModel.uiState.value.itemPendingDelete)
        assertEquals(0, viewModel.uiState.value.allItems.size)
    }
}
