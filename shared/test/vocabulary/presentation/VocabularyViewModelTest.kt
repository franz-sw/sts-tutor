package de.franzsw.ststutor.vocabulary.presentation

import de.franzsw.ststutor.vocabulary.domain.ChatHistoryPort
import de.franzsw.ststutor.vocabulary.domain.ChatHistorySession
import de.franzsw.ststutor.vocabulary.domain.LiveHistoryPort
import de.franzsw.ststutor.vocabulary.domain.LiveHistorySummary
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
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

    private class FakeChatHistoryPort(
        initialSessions: List<ChatHistorySession> = emptyList(),
    ) : ChatHistoryPort {
        val sessions = MutableStateFlow(initialSessions)

        override fun observeSessions(targetLanguage: String): Flow<List<ChatHistorySession>> =
            sessions.map { list ->
                list.filter { it.targetLanguage == targetLanguage }
                    .sortedByDescending { it.updatedAtEpochMs }
            }

        override suspend fun deleteSession(sessionId: String) {
            sessions.update { list -> list.filterNot { it.id == sessionId } }
        }

        override suspend fun deleteAllSessions(targetLanguage: String) {
            sessions.update { list -> list.filterNot { it.targetLanguage == targetLanguage } }
        }
    }

    private class FakeLiveHistoryPort(
        initialSummaries: List<LiveHistorySummary> = emptyList(),
    ) : LiveHistoryPort {
        val summaries = MutableStateFlow(initialSummaries)

        override fun observeSummaries(targetLanguage: String): Flow<List<LiveHistorySummary>> =
            summaries.map { list ->
                list.filter { it.targetLanguage == targetLanguage }
                    .sortedByDescending { it.createdAtEpochMs }
            }

        override suspend fun deleteSummary(summaryId: String) {
            summaries.update { list -> list.filterNot { it.id == summaryId } }
        }

        override suspend fun deleteAllSummaries(targetLanguage: String) {
            summaries.update { list -> list.filterNot { it.targetLanguage == targetLanguage } }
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

    private fun createViewModel(
        provider: FakeTargetLanguageProvider = FakeTargetLanguageProvider("es"),
        vocabularyRepository: FakeVocabularyRepository = FakeVocabularyRepository(),
        chatHistoryPort: FakeChatHistoryPort = FakeChatHistoryPort(),
        liveHistoryPort: FakeLiveHistoryPort = FakeLiveHistoryPort(),
    ) = VocabularyViewModel(
        targetLanguageProvider = provider,
        vocabularyRepository = vocabularyRepository,
        chatHistoryPort = chatHistoryPort,
        liveHistoryPort = liveHistoryPort,
    )

    @Test
    fun initialLoadPopulatesItemsAndCountsAndFiltersCorrectly() = runTest {
        val repository = FakeVocabularyRepository(listOf(sampleActiveItem(), sampleMaintenanceItem()))
        val viewModel = createViewModel(vocabularyRepository = repository)

        val initial = viewModel.uiState.value
        assertFalse(initial.isLoading)
        assertEquals("es", initial.targetLanguage)
        assertEquals(DataTabSection.VOCABULARY, initial.selectedSection)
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
        val repository = FakeVocabularyRepository(listOf(sampleMaintenanceItem()))
        val viewModel = createViewModel(vocabularyRepository = repository)

        viewModel.onAction(VocabularyAction.ResetItem("maint-1"))

        val item = viewModel.uiState.value.allItems.single()
        assertEquals(VocabularyStatus.ACTIVE_TARGETING, item.status)
        assertEquals(0, item.practiceCount)
    }

    @Test
    fun deleteConfirmationFlowRemovesItemWhenConfirmed() = runTest {
        val active = sampleActiveItem()
        val repository = FakeVocabularyRepository(listOf(active))
        val viewModel = createViewModel(vocabularyRepository = repository)

        viewModel.onAction(VocabularyAction.RequestDeleteItem(active))
        assertNotNull(viewModel.uiState.value.pendingDeleteConfirmation)

        viewModel.onAction(VocabularyAction.DismissDeleteDialog)
        assertNull(viewModel.uiState.value.pendingDeleteConfirmation)
        assertEquals(1, viewModel.uiState.value.allItems.size)

        viewModel.onAction(VocabularyAction.RequestDeleteItem(active))
        viewModel.onAction(VocabularyAction.ConfirmDelete)
        assertNull(viewModel.uiState.value.pendingDeleteConfirmation)
        assertEquals(0, viewModel.uiState.value.allItems.size)
    }

    @Test
    fun sectionSwitchingAndTargetLanguageFilteringExposeChatAndLiveHistory() = runTest {
        val provider = FakeTargetLanguageProvider("de")
        val chatPort = FakeChatHistoryPort(
            listOf(
                ChatHistorySession("chat-de", "Coffee Shop", "de", 100L, 200L),
                ChatHistorySession("chat-es", "Tapas", "es", 150L, 300L),
            ),
        )
        val livePort = FakeLiveHistoryPort(
            listOf(
                LiveHistorySummary("live-de", "de", "Train Travel", "Practiced ticket phrases.", 400L),
                LiveHistorySummary("live-es", "es", "Weather", "Discussed seasons.", 500L),
            ),
        )
        val viewModel = createViewModel(
            provider = provider,
            chatHistoryPort = chatPort,
            liveHistoryPort = livePort,
        )

        assertEquals(listOf("chat-de"), viewModel.uiState.value.chatSessions.map { it.id })
        assertEquals(listOf("live-de"), viewModel.uiState.value.liveSummaries.map { it.id })

        viewModel.onAction(VocabularyAction.SelectSection(DataTabSection.CHAT))
        assertEquals(DataTabSection.CHAT, viewModel.uiState.value.selectedSection)

        viewModel.onAction(VocabularyAction.SelectSection(DataTabSection.LIVE))
        assertEquals(DataTabSection.LIVE, viewModel.uiState.value.selectedSection)

        provider.languageFlow.value = "es"
        assertEquals(listOf("chat-es"), viewModel.uiState.value.chatSessions.map { it.id })
        assertEquals(listOf("live-es"), viewModel.uiState.value.liveSummaries.map { it.id })
    }

    @Test
    fun toggleLiveSummaryExpandedExpandsAndCollapsesSummary() = runTest {
        val livePort = FakeLiveHistoryPort(
            listOf(LiveHistorySummary("live-1", "es", "Food", "Ordered lunch in Spanish.", 100L)),
        )
        val viewModel = createViewModel(liveHistoryPort = livePort)

        assertTrue(viewModel.uiState.value.expandedLiveSummaryIds.isEmpty())

        viewModel.onAction(VocabularyAction.ToggleLiveSummaryExpanded("live-1"))
        assertTrue("live-1" in viewModel.uiState.value.expandedLiveSummaryIds)

        viewModel.onAction(VocabularyAction.ToggleLiveSummaryExpanded("live-1"))
        assertFalse("live-1" in viewModel.uiState.value.expandedLiveSummaryIds)
    }

    @Test
    fun chatSingleAndBulkDeletionsRequireConfirmationAndPreserveOtherLanguages() = runTest {
        val chat1 = ChatHistorySession("de-1", "First", "de", 100L, 100L)
        val chat2 = ChatHistorySession("de-2", "Second", "de", 200L, 200L)
        val chatEs = ChatHistorySession("es-1", "Spanish", "es", 300L, 300L)
        val chatPort = FakeChatHistoryPort(listOf(chat1, chat2, chatEs))
        val viewModel = createViewModel(
            provider = FakeTargetLanguageProvider("de"),
            chatHistoryPort = chatPort,
        )

        viewModel.onAction(VocabularyAction.RequestDeleteChatSession(chat1))
        assertIs<DataDeleteConfirmation.ChatSession>(viewModel.uiState.value.pendingDeleteConfirmation)
        viewModel.onAction(VocabularyAction.DismissDeleteDialog)
        assertEquals(2, viewModel.uiState.value.chatSessions.size)

        viewModel.onAction(VocabularyAction.RequestDeleteChatSession(chat1))
        viewModel.onAction(VocabularyAction.ConfirmDelete)
        assertEquals(listOf("de-2"), viewModel.uiState.value.chatSessions.map { it.id })

        viewModel.onAction(VocabularyAction.RequestDeleteAllChatSessions)
        assertIs<DataDeleteConfirmation.AllChatSessions>(viewModel.uiState.value.pendingDeleteConfirmation)
        viewModel.onAction(VocabularyAction.ConfirmDelete)
        assertTrue(viewModel.uiState.value.chatSessions.isEmpty())
        assertEquals(listOf("es-1"), chatPort.sessions.value.map { it.id })
    }

    @Test
    fun liveSingleAndBulkDeletionsRequireConfirmationAndPreserveOtherLanguages() = runTest {
        val live1 = LiveHistorySummary("de-1", "de", "Topic 1", "Summary 1", 100L)
        val live2 = LiveHistorySummary("de-2", "de", "Topic 2", "Summary 2", 200L)
        val liveEs = LiveHistorySummary("es-1", "es", "Topic ES", "Summary ES", 300L)
        val livePort = FakeLiveHistoryPort(listOf(live1, live2, liveEs))
        val viewModel = createViewModel(
            provider = FakeTargetLanguageProvider("de"),
            liveHistoryPort = livePort,
        )

        viewModel.onAction(VocabularyAction.ToggleLiveSummaryExpanded("de-1"))
        viewModel.onAction(VocabularyAction.RequestDeleteLiveSummary(live1))
        assertIs<DataDeleteConfirmation.LiveSummary>(viewModel.uiState.value.pendingDeleteConfirmation)
        viewModel.onAction(VocabularyAction.DismissDeleteDialog)
        assertEquals(2, viewModel.uiState.value.liveSummaries.size)

        viewModel.onAction(VocabularyAction.RequestDeleteLiveSummary(live1))
        viewModel.onAction(VocabularyAction.ConfirmDelete)
        assertEquals(listOf("de-2"), viewModel.uiState.value.liveSummaries.map { it.id })
        assertFalse("de-1" in viewModel.uiState.value.expandedLiveSummaryIds)

        viewModel.onAction(VocabularyAction.RequestDeleteAllLiveSummaries)
        assertIs<DataDeleteConfirmation.AllLiveSummaries>(viewModel.uiState.value.pendingDeleteConfirmation)
        viewModel.onAction(VocabularyAction.ConfirmDelete)
        assertTrue(viewModel.uiState.value.liveSummaries.isEmpty())
        assertEquals(listOf("es-1"), livePort.summaries.value.map { it.id })
    }
}
