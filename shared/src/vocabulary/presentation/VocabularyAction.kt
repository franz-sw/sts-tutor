package de.franzsw.ststutor.vocabulary.presentation

import de.franzsw.ststutor.vocabulary.domain.VocabularyItem

sealed interface VocabularyAction {
    data class SelectFilter(val filter: VocabularyFilter) : VocabularyAction
    data class ResetItem(val itemId: String) : VocabularyAction
    data class RequestDeleteItem(val item: VocabularyItem) : VocabularyAction
    data object ConfirmDeleteItem : VocabularyAction
    data object DismissDeleteDialog : VocabularyAction
}
