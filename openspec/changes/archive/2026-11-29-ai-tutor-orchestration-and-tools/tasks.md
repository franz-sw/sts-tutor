# Tasks

## 1. Domain Contracts & UI State Models (`livetutor/domain/`)

- [x] 1.1 Define cross-feature port interfaces (`TutorSettingsPort`, `TutorVocabularyPort`) and snapshot models (`TutorSessionSettings`, `TutorSessionVocabulary`, `TutorVocabularyEntry`, `TutorPracticeOutcome`) in `shared/src/livetutor/domain/TutorPorts.kt` without importing `settings` or `vocabulary`; verify `.\kotlin.bat check` compiles cleanly.
- [x] 1.2 Define `TutorSessionUiState`, `TutorConnectionState`, `MinorIssueFeedback`, and `VocabularyActivityNotification` in `shared/src/livetutor/domain/TutorSessionUiState.kt`; verify `.\kotlin.bat check` compiles cleanly.

## 2. CEFR-Calibrated Prompt Builder (`TutorPromptBuilder`)

- [x] 2.1 Implement `TutorPromptBuilder` in `shared/src/livetutor/domain/TutorPromptBuilder.kt` with CEFR (`A1`–`C2`) pacing/complexity guidelines, target/user language rules, active & maintenance vocabulary injection, and major (verbal) vs. minor (`report_minor_issue`) error-handling instructions; verify `.\kotlin.bat check` compiles cleanly.
- [x] 2.2 Add unit tests in `shared/test/livetutor/domain/TutorPromptBuilderTest.kt` verifying CEFR level guidelines (`A1` through `C2`), target/native language insertion, vocabulary injection, and error-handling/tool instructions; verify `.\kotlin.bat test` passes.

## 3. Tool Schemas & Handlers (`TutorTools` & `TutorToolExecutor`)

- [x] 3.1 Define `ToolDefinition` schemas and argument DTOs in `shared/src/livetutor/domain/TutorTools.kt` for `save_unknown_vocabulary(term, explanation, context)`, `log_vocabulary_practice(term, contextNote)`, and `report_minor_issue(userUtterance, correctedUtterance, explanationInUserLanguage, category)`; verify `.\kotlin.bat check` compiles cleanly.
- [x] 3.2 Implement `TutorToolExecutor` in `shared/src/livetutor/domain/TutorToolExecutor.kt` handling JSON parsing/validation, `TutorVocabularyPort` calls, `MinorIssueFeedback` & `VocabularyActivityNotification` callbacks, and `ToolCallResult` responses (`2/3`, `moved_to_maintenance`, `{"status":"ok"}`, and `isError = true` on invalid inputs or unknown tools); verify `.\kotlin.bat check` compiles cleanly.
- [x] 3.3 Add unit tests in `shared/test/livetutor/domain/TutorToolExecutorTest.kt` covering valid calls, missing/invalid JSON, untracked terms, `2/3` vs `moved_to_maintenance` responses, and unknown tool names; verify `.\kotlin.bat test` passes.

## 4. Session Orchestration (`TutorSessionController`) & DI Wiring

- [x] 4.1 Implement `TutorSessionController` in `shared/src/livetutor/domain/TutorSessionController.kt` orchestrating readiness checks, prompt building, `ProviderRegistry` resolution, `AudioController` start/stop/mute/playback/barge-in flush, `RealtimeVoiceSession` event bridging, tool call dispatch, error handling, and `StateFlow<TutorSessionUiState>` updates; verify `.\kotlin.bat check` compiles cleanly.
- [x] 4.2 Wire `TutorPromptBuilder`, `TutorToolExecutor`, `TutorSessionController` in `shared/src/livetutor/di/LiveTutorModule.kt` and implement `TutorSettingsPort` + `TutorVocabularyPort` bridges in `shared/src/core/di/AppModule.kt` delegating to `SettingsRepository`, `SecureCredentialStore`, and `VocabularyRepository`; verify `.\kotlin.bat check` compiles cleanly.
- [x] 4.3 Add end-to-end unit tests in `shared/test/livetutor/domain/TutorSessionControllerTest.kt` using `FakeSpeechToSpeechProvider` and fake `AudioController` / `TutorSettingsPort` / `TutorVocabularyPort` doubles verifying startup readiness failures, full-duplex audio & barge-in, mute toggling, all three tool calls end-to-end, and clean teardown; verify `.\kotlin.bat test` and `.\kotlin.bat build` pass.
