package de.franzsw.ststutor.vocabulary.presentation

import de.franzsw.ststutor.vocabulary.domain.ChatHistorySession
import de.franzsw.ststutor.vocabulary.domain.LiveHistorySummary
import de.franzsw.ststutor.vocabulary.domain.VocabularyItem
import de.franzsw.ststutor.vocabulary.domain.VocabularyStatus

enum class DataTabSection(val label: String) {
    VOCABULARY("Vocabulary"),
    CHAT("Chat"),
    LIVE("Live"),
}

enum class VocabularyFilter(val label: String) {
    ALL("All"),
    ACTIVE_TARGETING("Active"),
    MAINTENANCE("Maintenance"),
}

sealed interface DataDeleteConfirmation {
    data class VocabularyWord(val item: VocabularyItem) : DataDeleteConfirmation
    data class ChatSession(val session: ChatHistorySession) : DataDeleteConfirmation
    data object AllChatSessions : DataDeleteConfirmation
    data class LiveSummary(val summary: LiveHistorySummary) : DataDeleteConfirmation
    data object AllLiveSummaries : DataDeleteConfirmation
}

data class VocabularyUiState(
    val targetLanguage: String = "",
    val selectedSection: DataTabSection = DataTabSection.VOCABULARY,
    val selectedFilter: VocabularyFilter = VocabularyFilter.ALL,
    val allItems: List<VocabularyItem> = emptyList(),
    val chatSessions: List<ChatHistorySession> = emptyList(),
    val liveSummaries: List<LiveHistorySummary> = emptyList(),
    val expandedLiveSummaryIds: Set<String> = emptySet(),
    val pendingDeleteConfirmation: DataDeleteConfirmation? = null,
    val isLoading: Boolean = true,
) {
    val activeCount: Int
        get() = allItems.count { it.status == VocabularyStatus.ACTIVE_TARGETING }

    val maintenanceCount: Int
        get() = allItems.count { it.status == VocabularyStatus.MAINTENANCE }

    val filteredItems: List<VocabularyItem>
        get() = when (selectedFilter) {
            VocabularyFilter.ALL -> allItems
            VocabularyFilter.ACTIVE_TARGETING -> allItems.filter { it.status == VocabularyStatus.ACTIVE_TARGETING }
            VocabularyFilter.MAINTENANCE -> allItems.filter { it.status == VocabularyStatus.MAINTENANCE }
        }
}
