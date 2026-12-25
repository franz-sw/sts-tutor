# Proposal

## Why

The **Data** tab (`VocabularyRoute`) currently only surfaces tracked vocabulary, leaving saved **Chat** sessions and **Live** session summaries without a unified place to review or clean up history—and Live session summaries have no UI or deletion support at all. Users need a single place in the Data tab to browse, inspect, and delete both Chat and Live history separately for their active target language.

## What Changes

- Restructure the Data tab (`VocabularyScreen`) with a top segmented selector (`Vocabulary | Chat | Live`) while keeping the active target language badge in the header.
- Add a **Chat** history section in the Data tab showing saved Chat sessions filtered by the active target language:
  - Tapping a session card navigates to the **Chat** tab and opens that saved session.
  - Each item has a **Delete** action with a confirmation dialog (deleting both DB rows and stored audio files).
  - A **Delete All** action with a confirmation dialog deletes all saved Chat sessions and their audio files for the active target language.
- Add a **Live** history section in the Data tab showing saved Live session summaries filtered by the active target language:
  - Tapping a summary card expands/collapses the full summary text.
  - Each item has a **Delete** action with a confirmation dialog.
  - A **Delete All** action with a confirmation dialog deletes all saved Live session summaries for the active target language.
- Extend `ChatSessionRepository` / `ChatDao` and `SessionSummaryRepository` / `SessionSummaryDao` with target-language-scoped bulk deletion (and single-item deletion for Live summaries), wired into the Data tab via domain ports in `core/di/AppModule.kt` to preserve feature isolation.

## Capabilities

### New Capabilities
- `data-tab-history`: Unified Data tab segmented sections (`Vocabulary | Chat | Live`), target-language-filtered Chat and Live history lists, expandable Live summary cards, deep-opening a Chat session from Data into the Chat tab, and confirmation-gated single and bulk deletion.

### Modified Capabilities
- `chat-tutor-sessions`: Add target-language-filtered session observation and bulk deletion of all saved sessions and their local audio files for a target language.
- `session-summarization`: Add single-summary deletion by ID and bulk deletion of all summaries for a target language.

## Impact

- `shared/src/vocabulary/`: `VocabularyScreen`, `VocabularyViewModel`, `VocabularyUiState`, `VocabularyAction`, and new domain ports (`ChatHistoryPort`, `LiveHistoryPort`) in `vocabulary/domain/`.
- `shared/src/chat/`: `ChatDao`, `ChatSessionRepository`, `ChatSessionRepositoryImpl`, `ChatScreen` / `ChatViewModel` (accepting an optional initial/pending session ID to open when navigated from Data).
- `shared/src/livetutor/`: `SessionSummaryDao`, `SessionSummaryRepository`, `SessionSummaryRepositoryImpl`.
- `shared/src/core/di/AppModule.kt` & `shared/src/App.kt`: Wiring `ChatHistoryPort` / `LiveHistoryPort` and coordinating cross-tab navigation from Data to Chat.
