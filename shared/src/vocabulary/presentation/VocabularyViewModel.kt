package de.franzsw.ststutor.vocabulary.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.franzsw.ststutor.vocabulary.domain.ChatHistoryPort
import de.franzsw.ststutor.vocabulary.domain.ChatHistorySession
import de.franzsw.ststutor.vocabulary.domain.LiveHistoryPort
import de.franzsw.ststutor.vocabulary.domain.LiveHistorySummary
import de.franzsw.ststutor.vocabulary.domain.TargetLanguageProvider
import de.franzsw.ststutor.vocabulary.domain.VocabularyItem
import de.franzsw.ststutor.vocabulary.domain.VocabularyRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class VocabularyViewModel(
    private val targetLanguageProvider: TargetLanguageProvider,
    private val vocabularyRepository: VocabularyRepository,
    private val chatHistoryPort: ChatHistoryPort,
    private val liveHistoryPort: LiveHistoryPort,
) : ViewModel() {

    private data class LanguageDataSnapshot(
        val targetLanguage: String,
        val vocabularyItems: List<VocabularyItem>,
        val chatSessions: List<ChatHistorySession>,
        val liveSummaries: List<LiveHistorySummary>,
    )

    private val _uiState = MutableStateFlow(VocabularyUiState())
    val uiState: StateFlow<VocabularyUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            targetLanguageProvider.targetLanguage
                .flatMapLatest { language ->
                    combine(
                        vocabularyRepository.observeVocabulary(language),
                        chatHistoryPort.observeSessions(language),
                        liveHistoryPort.observeSummaries(language),
                    ) { items, chatSessions, liveSummaries ->
                        LanguageDataSnapshot(
                            targetLanguage = language,
                            vocabularyItems = items,
                            chatSessions = chatSessions,
                            liveSummaries = liveSummaries,
                        )
                    }
                }
                .collect { snapshot ->
                    _uiState.update { current ->
                        current.copy(
                            targetLanguage = snapshot.targetLanguage,
                            allItems = snapshot.vocabularyItems,
                            chatSessions = snapshot.chatSessions,
                            liveSummaries = snapshot.liveSummaries,
                            isLoading = false,
                        )
                    }
                }
        }
    }

    fun onAction(action: VocabularyAction) {
        when (action) {
            is VocabularyAction.SelectSection -> {
                _uiState.update { it.copy(selectedSection = action.section) }
            }

            is VocabularyAction.SelectFilter -> {
                _uiState.update { it.copy(selectedFilter = action.filter) }
            }

            is VocabularyAction.ResetItem -> {
                viewModelScope.launch {
                    vocabularyRepository.resetWord(action.itemId)
                }
            }

            is VocabularyAction.RequestDeleteItem -> {
                _uiState.update {
                    it.copy(pendingDeleteConfirmation = DataDeleteConfirmation.VocabularyWord(action.item))
                }
            }

            is VocabularyAction.RequestDeleteChatSession -> {
                _uiState.update {
                    it.copy(pendingDeleteConfirmation = DataDeleteConfirmation.ChatSession(action.session))
                }
            }

            VocabularyAction.RequestDeleteAllChatSessions -> {
                if (_uiState.value.chatSessions.isEmpty()) return
                _uiState.update {
                    it.copy(pendingDeleteConfirmation = DataDeleteConfirmation.AllChatSessions)
                }
            }

            is VocabularyAction.ToggleLiveSummaryExpanded -> {
                _uiState.update { current ->
                    val updated = if (action.summaryId in current.expandedLiveSummaryIds) {
                        current.expandedLiveSummaryIds - action.summaryId
                    } else {
                        current.expandedLiveSummaryIds + action.summaryId
                    }
                    current.copy(expandedLiveSummaryIds = updated)
                }
            }

            is VocabularyAction.RequestDeleteLiveSummary -> {
                _uiState.update {
                    it.copy(pendingDeleteConfirmation = DataDeleteConfirmation.LiveSummary(action.summary))
                }
            }

            VocabularyAction.RequestDeleteAllLiveSummaries -> {
                if (_uiState.value.liveSummaries.isEmpty()) return
                _uiState.update {
                    it.copy(pendingDeleteConfirmation = DataDeleteConfirmation.AllLiveSummaries)
                }
            }

            VocabularyAction.ConfirmDelete -> {
                val pending = _uiState.value.pendingDeleteConfirmation ?: return
                val targetLanguage = _uiState.value.targetLanguage
                _uiState.update { current ->
                    val updatedExpanded = when (pending) {
                        is DataDeleteConfirmation.LiveSummary -> current.expandedLiveSummaryIds - pending.summary.id
                        DataDeleteConfirmation.AllLiveSummaries -> emptySet()
                        else -> current.expandedLiveSummaryIds
                    }
                    current.copy(
                        pendingDeleteConfirmation = null,
                        expandedLiveSummaryIds = updatedExpanded,
                    )
                }
                viewModelScope.launch {
                    when (pending) {
                        is DataDeleteConfirmation.VocabularyWord -> {
                            vocabularyRepository.deleteWord(pending.item.id)
                        }

                        is DataDeleteConfirmation.ChatSession -> {
                            chatHistoryPort.deleteSession(pending.session.id)
                        }

                        DataDeleteConfirmation.AllChatSessions -> {
                            chatHistoryPort.deleteAllSessions(targetLanguage)
                        }

                        is DataDeleteConfirmation.LiveSummary -> {
                            liveHistoryPort.deleteSummary(pending.summary.id)
                        }

                        DataDeleteConfirmation.AllLiveSummaries -> {
                            liveHistoryPort.deleteAllSummaries(targetLanguage)
                        }
                    }
                }
            }

            VocabularyAction.DismissDeleteDialog -> {
                _uiState.update { it.copy(pendingDeleteConfirmation = null) }
            }
        }
    }
}
