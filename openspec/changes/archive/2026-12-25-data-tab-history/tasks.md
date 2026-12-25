# Tasks

## 1. Repository & DAO History Extensions

- [x] 1.1 Extend `ChatDao`, `ChatSessionRepository`, and `ChatSessionRepositoryImpl` with `observeSessionsByTargetLanguage(targetLanguage)`, `getSessionIdsByTargetLanguage(targetLanguage)`, and `deleteSessionsByTargetLanguage(targetLanguage)`, and verify with unit tests covering language filtering and bulk deletion.
- [x] 1.2 Extend `SessionSummaryDao`, `SessionSummaryRepository`, and `SessionSummaryRepositoryImpl` with `deleteById(id)` and `deleteAllByTargetLanguage(targetLanguage)`, and verify with unit tests covering single-item and language-scoped deletion.

## 2. Domain Ports & Cross-Feature Wiring

- [x] 2.1 Add `ChatHistorySession`, `ChatHistoryPort`, `LiveHistorySummary`, and `LiveHistoryPort` in `shared/src/vocabulary/domain/`, and wire their implementations in `shared/src/core/di/AppModule.kt` (including `ChatAudioStorage.deleteSessionAudio(..., permanent = true)` cleanup for single and bulk Chat deletions); verify compilation via `.\kotlin.bat check`.

## 3. Data Tab Presentation & ViewModel

- [x] 3.1 Update `VocabularyUiState`, `VocabularyAction`, and `VocabularyViewModel` to manage `DataTabSection` (`VOCABULARY`, `CHAT`, `LIVE`), target-language-filtered Chat/Live history streams, expandable Live summary IDs, and `DataDeleteConfirmation` dialogs; verify with `VocabularyViewModel` unit tests covering section switching, Live expand/collapse, and confirmed vs. canceled single and bulk deletions.
- [x] 3.2 Update `VocabularyScreen` with the segmented `Vocabulary | Chat | Live` selector, Chat history list (tap card to open, Delete button, Delete All button), Live history list (tap card to expand/collapse summary, Delete button, Delete All button), and unified confirmation `AlertDialog`; verify compilation via `.\kotlin.bat check`.

## 4. Data-to-Chat Session Navigation

- [x] 4.1 Wire `onOpenChatSession` from `vocabularyEntries` through `App.kt` (`pendingChatSessionId`) into `chatEntries` / `ChatRoot` so tapping a Chat session in the Data tab switches to `ChatRoute` and opens that saved session in `ChatViewModel`; verify full build and unit test suite with `.\kotlin.bat test` and `.\kotlin.bat check`.
