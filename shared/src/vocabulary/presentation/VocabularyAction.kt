package de.franzsw.ststutor.vocabulary.presentation

import de.franzsw.ststutor.vocabulary.domain.ChatHistorySession
import de.franzsw.ststutor.vocabulary.domain.LiveHistorySummary
import de.franzsw.ststutor.vocabulary.domain.VocabularyItem

sealed interface VocabularyAction {
    data class SelectSection(val section: DataTabSection) : VocabularyAction
    data class SelectFilter(val filter: VocabularyFilter) : VocabularyAction
    data class ResetItem(val itemId: String) : VocabularyAction
    data class RequestDeleteItem(val item: VocabularyItem) : VocabularyAction
    data class RequestDeleteChatSession(val session: ChatHistorySession) : VocabularyAction
    data object RequestDeleteAllChatSessions : VocabularyAction
    data class ToggleLiveSummaryExpanded(val summaryId: String) : VocabularyAction
    data class RequestDeleteLiveSummary(val summary: LiveHistorySummary) : VocabularyAction
    data object RequestDeleteAllLiveSummaries : VocabularyAction
    data object ConfirmDelete : VocabularyAction
    data object DismissDeleteDialog : VocabularyAction
}
