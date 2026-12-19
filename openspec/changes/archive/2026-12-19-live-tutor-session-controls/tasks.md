# Tasks

## 1. Settings model and persistence

- [x] 1.1 Add `includeVocabularyInSession: Boolean = true` to `AppSettings` and `TutorSessionSettings` (appended last to preserve positional construction), extend `SettingsLocalDataSource`, `SettingsRepository`, and `SettingsRepositoryImpl` with `updateIncludeVocabularyInSession(enabled)`, and update the affected test fakes (`SettingsRepositoryImplTest`, `SettingsViewModelTest`); verify `.\kotlin.bat test` compiles and existing settings tests pass.
- [x] 1.2 Persist the flag in `AndroidSettingsLocalDataSource` with `booleanPreferencesKey("include_vocabulary_in_session")`, defaulting to `true` when absent, and add coverage in `SettingsRepositoryImplTest` plus an `AndroidSettingsLocalDataSourceTest` that reopens the DataStore and asserts a saved `false` survives; verify `.\kotlin.bat test` passes.

## 2. Session vocabulary gating and prompt

- [x] 2.1 Add `TutorTools.definitionsFor(includeVocabulary: Boolean)` returning all definitions when enabled and only `reportMinorIssueDefinition` when disabled, with a focused unit test of both lists; verify `.\kotlin.bat test` passes.
- [x] 2.2 Update `TutorSessionController.start()` to skip `getSessionVocabulary()` and use `TutorTools.definitionsFor(...)` when `includeVocabularyInSession` is false; extend `TutorSessionControllerTest` to assert the vocabulary port is not called, `session.config.tools` contains only `report_minor_issue`, and the prompt has no vocabulary guidance; verify `.\kotlin.bat test` passes.
- [x] 2.3 Make `TutorPromptBuilder` emit the save-unknown-word rule and `## Vocabulary Reinforcement` section only when the opt-in is enabled, using a `## Conversation Rules` section without vocabulary tool names when disabled; extend `TutorPromptBuilderTest` for both modes, including the additional-system-prompt suffix; verify `.\kotlin.bat test` passes.
- [x] 2.4 Add a `TutorToolExecutor` guard that returns an error result without calling the vocabulary port for `save_unknown_vocabulary` or `log_vocabulary_practice` when the opt-in is disabled; extend `TutorToolExecutorTest` to assert the error and absence of writes; verify `.\kotlin.bat test` passes.

## 3. Session timestamp and Live Tutor state

- [x] 3.1 Add `sessionStartedAtEpochMs: Long?` to `TutorSessionUiState`, set it from `nowProvider` on the first `Connected` event, clear it on start/stop/disconnect/fatal error, and mirror it in `LiveTutorUiState`; extend `TutorSessionControllerTest` to assert set, clear, and reset-for-a-new-session behavior; verify `.\kotlin.bat test` passes.
- [x] 3.2 Add `TutorSettingsPort.updateIncludeVocabularyInSession(enabled)` with the `AppModule` adapter delegating to `SettingsRepository`, expose `includeVocabularyInSession` in `LiveTutorUiState`, and add the `SetIncludeVocabularyInSession` action in `LiveTutorViewModel`; extend `LiveTutorViewModelTest` to assert reactive checkbox state and that the action persists through the port; verify `.\kotlin.bat test` passes.

## 4. Live Tutor UI

- [x] 4.1 Render the "Include vocabulary in this session" checkbox below the Start Session/Retry control in `VoiceStatusSection`, bound to `includeVocabularyInSession` and hidden while connecting or connected; verify `.\kotlin.bat build` succeeds and manually confirm placement, persisted state, and hiding during a session.
- [x] 4.2 Render the elapsed counter in the voice status card while connecting or connected, ticking once per second via `LaunchedEffect` and formatting with `formatUsageDuration()`; verify `.\kotlin.bat build` succeeds and manually confirm it shows zero while connecting, advances while connected, and resets on the next session.
- [x] 4.3 Add `rememberLazyListState()` to the minor-feedback `LazyColumn` and a `LaunchedEffect` keyed on the newest issue ID that calls `animateScrollToItem(0)`; verify `.\kotlin.bat build` succeeds and manually confirm that a new hint scrolls a scrolled-down feed back to the top with newest-first order and uninterrupted audio.

## 5. Integration

- [x] 5.1 Run `.\kotlin.bat check` and `.\kotlin.bat test` from the repository root; verify the full suite passes and no Kotlin Toolchain, KMP boundary, or lint violations are reported.