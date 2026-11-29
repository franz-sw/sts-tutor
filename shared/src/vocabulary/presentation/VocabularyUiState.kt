package de.franzsw.ststutor.vocabulary.presentation

import de.franzsw.ststutor.vocabulary.domain.VocabularyItem
import de.franzsw.ststutor.vocabulary.domain.VocabularyStatus

enum class VocabularyFilter(val label: String) {
    ALL("All"),
    ACTIVE_TARGETING("Active"),
    MAINTENANCE("Maintenance"),
}

data class VocabularyUiState(
    val targetLanguage: String = "",
    val selectedFilter: VocabularyFilter = VocabularyFilter.ALL,
    val allItems: List<VocabularyItem> = emptyList(),
    val itemPendingDelete: VocabularyItem? = null,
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
