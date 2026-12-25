# Design

## Context

The Data tab (`VocabularyRoute`) renders `VocabularyScreen` backed by `VocabularyViewModel` in `shared/src/vocabulary/`. Currently it only observes `VocabularyRepository` for the active target language. Meanwhile, `ChatSessionRepository` (`shared/src/chat/`) persists `ChatSession`s and `ChatAudioStorage` manages their audio files, and `SessionSummaryRepository` (`shared/src/livetutor/`) persists `SessionSummary`s. Feature packages are strictly isolated and cannot import one another; cross-feature dependencies are bridged via domain ports wired in `shared/src/core/di/AppModule.kt`.

## Goals / Non-Goals

**Goals:**
- Host `Vocabulary`, `Chat`, and `Live` sections under a segmented selector in `VocabularyScreen` while keeping `VocabularyViewModel` decoupled from `chat/` and `livetutor/`.
- Ensure single and bulk Chat session deletions remove both Room rows and app-private audio files.
- Support tapping a Chat session in Data to switch to the `Chat` tab and load that session without breaking `app-navigation-shell`'s `data object ChatRoute`.
- Gate every single-item and `Delete All` action behind an explicit confirmation dialog.

**Non-Goals:**
- Adding `Delete All` to the `Vocabulary` section.
- Editing Chat session titles or Live session summaries.
- Cross-language history views (all three Data sections remain scoped to the active target language).

## Decisions

1. **Feature-isolated history ports in `vocabulary/domain/` wired in `AppModule.kt`**
   - Define lightweight domain models and ports (`ChatHistorySession`, `ChatHistoryPort`, `LiveHistorySummary`, `LiveHistoryPort`) in `shared/src/vocabulary/domain/`.
   - Implement both ports in `shared/src/core/di/AppModule.kt` delegating to `ChatSessionRepository`, `ChatAudioStorage`, and `SessionSummaryRepository`.
   - *Alternative considered*: Moving `ChatSessionRepository` and `SessionSummaryRepository` into `core/`. Rejected because it breaks feature ownership and diverges from the existing `TargetLanguageProvider`, `TutorVocabularyPort`, and `ChatVocabularyPort` port pattern.

2. **Target-language filtering and bulk deletion in `ChatDao` & `SessionSummaryDao`**
   - Add `observeSessionsByTargetLanguage(targetLanguage)` and `getSessionIdsByTargetLanguage(targetLanguage)` / `deleteSessionsByTargetLanguage(targetLanguage)` to `ChatDao` and `ChatSessionRepository`.
   - In `ChatHistoryPort.deleteAllSessions(targetLanguage)`, collect the target language's session IDs first, delete the DB rows, and call `ChatAudioStorage.deleteSessionAudio(id, permanent = true)` for each ID.
   - Add `deleteById(id)` and `deleteAllByTargetLanguage(targetLanguage)` to `SessionSummaryDao` and `SessionSummaryRepository`.
   - *Alternative considered*: Injecting `ChatAudioStorage` into `ChatSessionRepositoryImpl`. Rejected to keep `ChatSessionRepositoryImpl` focused on Room persistence, matching `ChatViewModel`'s existing separation.

3. **Opening a Chat session from Data via app-shell state**
   - Keep `ChatRoute` as a `@Serializable data object` in `AppRoutes.kt`.
   - Add `onOpenChatSession: (String) -> Unit` to `vocabularyEntries(backStack, onOpenChatSession)`.
   - In `App.kt`, store `pendingChatSessionId: String?` in `remember { mutableStateOf<String?>(null) }`. When `onOpenChatSession(sessionId)` fires, set `pendingChatSessionId = sessionId` and call `selectTopLevelRoute(backStack, ChatRoute)`.
   - Pass `pendingChatSessionId` and `onConsumePendingChatSession: () -> Unit` into `chatEntries(...)` -> `ChatRoot(...)`, which invokes `viewModel.onAction(ChatAction.OpenSession(id))` (or a dedicated `openSavedSession` call) in a `LaunchedEffect` and clears the pending ID.
   - *Alternative considered*: Parameterizing `ChatRoute(val sessionId: String? = null)`. Rejected because `app-navigation-shell` specifies `data object ChatRoute` and bottom-bar selection compares `currentRoute == destination.route`.

4. **Unified confirmation state in `VocabularyUiState`**
   - Model `selectedSection: DataTabSection` (`VOCABULARY`, `CHAT`, `LIVE`), `expandedLiveSummaryIds: Set<String>`, and `pendingDeleteConfirmation: DataDeleteConfirmation?` (a sealed interface covering `VocabularyItem`, `ChatSession`, `AllChatSessions`, `LiveSummary`, `AllLiveSummaries`) in `VocabularyUiState`.
   - Render a single `AlertDialog` in `VocabularyScreen` driven by `pendingDeleteConfirmation`.

## Risks / Trade-offs

- **Ephemeral `pendingChatSessionId` in `App.kt`**: If process death occurs in the exact frame between tapping a Chat item in Data and `ChatRoot` consuming the ID, the pending ID would be lost. Since `LaunchedEffect` runs immediately on composition of `ChatRoot`, the window is negligible and `ChatViewModel` persists the active session once opened.
- **No `Delete All` on Vocabulary**: Intentionally scoped to `Chat` and `Live` as requested; can be added later using the same `DataDeleteConfirmation` sealed interface if needed.
