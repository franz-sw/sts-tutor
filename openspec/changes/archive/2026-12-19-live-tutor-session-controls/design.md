# Design

## Context

See `proposal.md` for motivation. The relevant current shape:

- `TutorSessionController.start()` unconditionally calls `TutorVocabularyPort.getSessionVocabulary()` and passes `TutorTools.definitions` (all three tools) to the provider.
- `TutorPromptBuilder` always emits the unknown-vocabulary saving rule and a `## Vocabulary Reinforcement` section, even when the vocabulary lists are empty.
- `TutorSessionController` already tracks `connectedAt` with an injected `nowProvider` for usage logging, but exposes no session-start timestamp to the UI.
- `LiveTutorViewModel` observes `TutorSettingsPort.observeSettings()`; `TutorSettingsPort` is currently read-only.
- Non-sensitive preferences live in `AppSettings` and are persisted by `AndroidSettingsLocalDataSource` in the `app_settings` DataStore. `TutorSettingsPort` is adapted to `SettingsRepository` in `core/di/AppModule.kt`.
- The minor-feedback feed is newest-first (`asReversed()`) and its `LazyColumn` has no scroll state.

## Goals / Non-Goals

**Goals:**

- Show a deterministic elapsed-session counter that resets per session.
- Make vocabulary participation a persisted, pre-session choice that fully removes vocabulary context, tools, and prompt guidance when off.
- Keep the newest minor-feedback card visible without changing feed ordering or interrupting audio.

**Non-Goals:**

- Any "max context messages" setting or conversation-history pruning (deferred; no xAI session parameter and no client-side history).
- A Settings-screen control for `includeVocabularyInSession`; the only control is on Live Tutor.
- Changes to `VoiceSessionConfig`, the Grok wire protocol, or usage accounting.

## Decisions

### 1. Persist the opt-in in `AppSettings`, write it through `TutorSettingsPort`

Add `includeVocabularyInSession: Boolean = true` to `AppSettings` and `TutorSessionSettings` (both appended at the end of their constructor parameter lists to preserve existing positional construction). Persist it with a `booleanPreferencesKey("include_vocabulary_in_session")` in `AndroidSettingsLocalDataSource`; a missing key maps to `true`.

`TutorSettingsPort` gains `suspend fun updateIncludeVocabularyInSession(enabled: Boolean)`. The `AppModule` adapter delegates to `SettingsRepository`, so `livetutor/presentation` still depends only on its own domain while the write reaches the settings store.

Alternatives considered:
- A separate Live Tutor DataStore: rejected because it duplicates preference infrastructure and splits "session preferences" across two stores.
- In-memory state only: rejected because the choice must survive restarts.

### 2. Gate vocabulary at session start, with a defensive tool-executor guard

`TutorSessionController.start()` reads `settings.includeVocabularyInSession` and:

- skips `getSessionVocabulary()` entirely when disabled, passing an empty `TutorSessionVocabulary` to the prompt builder;
- registers `TutorTools.definitionsFor(includeVocabulary = settings.includeVocabularyInSession)` instead of the full list;
- passes the flag to the prompt builder via `TutorSessionSettings` (no signature change).

`TutorTools.definitionsFor(false)` returns only `reportMinorIssueDefinition`, centralizing the tool policy instead of filtering by name strings in the controller.

As defense in depth, `TutorToolExecutor.execute()` rejects `save_unknown_vocabulary` and `log_vocabulary_practice` calls with an error result when `settings.includeVocabularyInSession` is false. The tools are not offered, so this should never fire, but it guarantees a hallucinated call cannot write vocabulary.

Alternatives considered:
- Filter only in the UI: rejected because the model would still receive vocabulary tools and instructions.
- Keep all tools but tell the model not to use them: rejected because it wastes tool schema tokens and leaves a write path open.

### 3. Make prompt sections conditional, not merely empty

`TutorPromptBuilder` branches on `settings.includeVocabularyInSession`:

- enabled: current behavior (unknown-vocabulary rule with `save_unknown_vocabulary`, reinforcement section, `log_vocabulary_practice` guidance);
- disabled: a `## Conversation Rules` section without the save-word rule, and no `## Vocabulary Reinforcement` section at all.

This keeps disabled prompts free of vocabulary tool names, which the specs assert. The additional system prompt suffix behavior is unchanged.

### 4. Expose a session-start timestamp; tick in the composable

`TutorSessionUiState` gains `sessionStartedAtEpochMs: Long?`. `TutorSessionController` sets it from the existing `nowProvider` on `VoiceSessionEvent.Connected` (only the first Connected of a session) and clears it on start, stop, disconnect, and fatal error. `LiveTutorUiState` mirrors it.

The composable renders the counter while `CONNECTING` or `CONNECTED`, using a `LaunchedEffect` keyed on the timestamp and connection state that updates a local `now` value once per second. Elapsed seconds are formatted with the existing `formatUsageDuration()`. While connecting, the timestamp is null and the counter shows zero.

Alternatives considered:
- A ViewModel ticker: rejected because an infinite 1-second coroutine in `viewModelScope` makes existing `advanceUntilIdle()` tests run forever and would require injecting a test ticker through every test.
- A controller ticker updating `StateFlow`: rejected for the same test complexity, plus it would make a display concern drive domain state updates.

The controller timestamp remains unit-testable with the existing `nowProvider` fake.

### 5. Auto-scroll keyed on the newest issue ID

Give the minor-feedback `LazyColumn` a `rememberLazyListState()` and a `LaunchedEffect(state.visibleMinorIssues.firstOrNull()?.id)` that calls `animateScrollToItem(0)` when the list is non-empty. Because the list is newest-first, index 0 is always the latest card. Dismissing a non-top card leaves the key unchanged; a new card changes it and scrolls to the top.

Alternatives considered:
- `reverseLayout = true`: rejected because it would invert the existing newest-first layout and dismissal behavior for no benefit.
- `snapshotFlow` on the first ID: equivalent, but the `LaunchedEffect` key is simpler and idiomatic.

## Risks / Trade-offs

- **Wall-clock counter can jump if system time changes** → Accepted for consistency with usage logging, which uses the same clock source; a monotonic cross-platform clock would add complexity for little user value.
- **Elapsed value is not in `LiveTutorUiState`** → The counter is display-only and the timestamp is unit-testable; the project has no Compose UI test dependency, so a UI-local ticker is not a coverage regression.
- **Interface additions ripple into test fakes** → Mechanical updates to `TutorSettingsPort`, `SettingsRepository`, and `SettingsLocalDataSource` fakes; no behavior risk.
- **Model may still attempt a vocabulary tool when disabled** → The executor guard returns an error result without persisting anything.
- **Checkbox hidden during CONNECTING** → Intentional: the session configuration is fixed once start begins.

## Migration Plan

No data migration. Existing installs have no `include_vocabulary_in_session` key, so they read the default `true` and keep current behavior. Rolling back to the previous app version is safe because the extra DataStore key is ignored by older code.

## Open Questions

None. All decisions needed for the task breakdown are captured above.