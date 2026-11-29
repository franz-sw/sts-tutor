package de.franzsw.ststutor.vocabulary.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.franzsw.ststutor.vocabulary.domain.TargetLanguageProvider
import de.franzsw.ststutor.vocabulary.domain.VocabularyRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class VocabularyViewModel(
    private val targetLanguageProvider: TargetLanguageProvider,
    private val vocabularyRepository: VocabularyRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(VocabularyUiState())
    val uiState: StateFlow<VocabularyUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            targetLanguageProvider.targetLanguage
                .flatMapLatest { language ->
                    vocabularyRepository.observeVocabulary(language)
                        .map { items -> language to items }
                }
                .collect { (language, items) ->
                    _uiState.update { current ->
                        current.copy(
                            targetLanguage = language,
                            allItems = items,
                            isLoading = false,
                        )
                    }
                }
        }
    }

    fun onAction(action: VocabularyAction) {
        when (action) {
            is VocabularyAction.SelectFilter -> {
                _uiState.update { it.copy(selectedFilter = action.filter) }
            }

            is VocabularyAction.ResetItem -> {
                viewModelScope.launch {
                    vocabularyRepository.resetWord(action.itemId)
                }
            }

            is VocabularyAction.RequestDeleteItem -> {
                _uiState.update { it.copy(itemPendingDelete = action.item) }
            }

            VocabularyAction.ConfirmDeleteItem -> {
                val pending = _uiState.value.itemPendingDelete ?: return
                _uiState.update { it.copy(itemPendingDelete = null) }
                viewModelScope.launch {
                    vocabularyRepository.deleteWord(pending.id)
                }
            }

            VocabularyAction.DismissDeleteDialog -> {
                _uiState.update { it.copy(itemPendingDelete = null) }
            }
        }
    }
}
