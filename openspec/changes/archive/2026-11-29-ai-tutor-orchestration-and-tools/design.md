# Design

## Context

See `proposal.md` for motivation and `specs/` for behavioral requirements.

Existing building blocks in `shared/src/`:
- `settings/domain/`: `SettingsRepository`, `SecureCredentialStore`, `AppSettings`, `CefrLevel`.
- `vocabulary/domain/`: `VocabularyRepository`, `SessionVocabulary`, `VocabularyItem`, `VocabularyStatus`.
- `livetutor/domain/`: `SpeechToSpeechProvider`, `ProviderRegistry`, `RealtimeVoiceSession`, `VoiceSessionConfig`, `VoiceSessionEvent`, `ToolDefinition`, `ToolCallRequest`, `ToolCallResult`, `AudioController`.

Architectural constraint from `AGENTS.md`: feature packages (`livetutor`, `vocabulary`, `settings`) must never import another feature's code; cross-feature wiring lives in `core/di/AppModule.kt` (as already established by `TargetLanguageProvider` in `vocabulary/domain/`).

## Goals / Non-Goals

**Goals:**
- Provide `TutorSessionController` in `shared/src/livetutor/domain/` to manage the full lifecycle of a voice tutoring session and emit `TutorSessionUiState`.
- Provide `TutorPromptBuilder` in `shared/src/livetutor/domain/` to build deterministic, CEFR-calibrated (`A1`–`C2`) system instructions with injected vocabulary and tool rules.
- Define tool schemas (`ToolDefinition`) and execution handlers for `save_unknown_vocabulary`, `log_vocabulary_practice`, and `report_minor_issue`.
- Bridge `SettingsRepository`, `SecureCredentialStore`, and `VocabularyRepository` to `livetutor` in `core/di/AppModule.kt` without creating cross-feature imports.
- Verify orchestration, prompt generation, and all three tool-call flows end-to-end using `FakeSpeechToSpeechProvider` and domain fakes.

**Non-Goals:**
- Building the `LiveTutorScreen` Compose UI or `LiveTutorViewModel` (this change exposes `TutorSessionController` and `TutorSessionUiState` for a subsequent UI change).
- Modifying `GrokVoiceProvider`, `VocabularyReinforcementEngine`, or `SettingsRepository` internals.

## Decisions

### 1. Cross-Feature Isolation via Port Interfaces in `livetutor/domain/`
- **Decision**: Define narrow port interfaces in `livetutor/domain/`—`TutorSettingsPort` (reads current `TutorSessionSettings` + API key for `providerId`) and `TutorVocabularyPort` (fetches `TutorSessionVocabulary`, adds unknown words, and logs practice by normalized term)—and implement them in `core/di/AppModule.kt` by delegating to `SettingsRepository`, `SecureCredentialStore`, and `VocabularyRepository`.
- **Rationale**: Preserves strict feature isolation (`livetutor` never imports `settings` or `vocabulary`), mirrors the existing `TargetLanguageProvider` pattern, and keeps `TutorSessionController` unit tests free of Room/DataStore dependencies.
- **Alternative considered**: Moving `TutorSessionController` to `core/domain/`. Rejected because live tutoring orchestration is core `livetutor` domain logic and belongs in the `livetutor` feature slice.

### 2. `TutorPromptBuilder` as a Pure Stateless Component
- **Decision**: Implement `TutorPromptBuilder` as a pure Kotlin class/object with `build(settings: TutorSessionSettings, vocabulary: TutorSessionVocabulary): String`.
- **Rationale**: Pure input-to-string transformation is deterministic, easy to snapshot/assert in unit tests, and decoupled from provider transport. Each CEFR level (`A1`–`C2`) maps to explicit vocabulary complexity, sentence length, speaking pace, and native-language fallback rules. Active targeting words (`practiceCount/3`) and due maintenance words are formatted into a dedicated section instructing the model to weave them in naturally and call `log_vocabulary_practice`.

### 3. Vendor-Agnostic Tool Schemas and Term-Based Practice Lookup
- **Decision**: Define `TutorTools` in `livetutor/domain/` containing the three `ToolDefinition` schemas (built with `kotlinx.serialization.json.buildJsonObject`) and a `TutorToolExecutor` that parses `ToolCallRequest.argumentsJson` using `Json { ignoreUnknownKeys = true }`.
- **Rationale**:
  - `save_unknown_vocabulary(term, explanation, context)` calls `TutorVocabularyPort.addUnknownWord(...)`, emits a `VocabularyActivityNotification` (`"Saved word: <term>"`), and returns JSON `{"status":"saved","term":...}`.
  - `log_vocabulary_practice(term, contextNote)` looks up the matching word in the active target language (case-insensitive trimmed match via `TutorVocabularyPort.recordPracticeByTerm(...)`), emits a `VocabularyActivityNotification` (`"Practiced: <term> (2/3)"` or `"Mastered: <term> (maintenance)"`), and returns JSON with `status` (`"active_targeting"` or `"moved_to_maintenance"`), `practiceCount`, and `targetCount` (`3`) so the model knows whether to continue targeting the word.
  - `report_minor_issue(userUtterance, correctedUtterance, explanationInUserLanguage, category)` appends a `MinorIssueFeedback` item to `TutorSessionUiState.minorIssues` and immediately returns `{"status":"ok"}` so the model does not speak about the error.
- **Error handling**: Invalid JSON, missing required arguments, or an unrecognized term/tool name returns `ToolCallResult(callId, outputJson = """{"error":"..."}""", isError = true)` rather than throwing or crashing the session.

### 4. Session Lifecycle & Audio/Event Bridging in `TutorSessionController`
- **Decision**: `TutorSessionController` manages a `MutableStateFlow<TutorSessionUiState>` and launches two child jobs per active session on an injected `CoroutineScope` (or `SupervisorJob` scope):
  1. **Audio capture -> provider**: collects `AudioController.capturedChunks` and calls `session.sendAudioChunk(chunk)` when not muted.
  2. **Provider events -> audio / tools / UI state**: collects `session.events` and handles `Connected`, `Disconnected`, `AudioOutputChunk`, `UserSpeechStarted` (flushes `AudioController.flushPlayback()` and sets `isUserSpeaking = true`, `isAssistantSpeaking = false`), `UserSpeechStopped`, `AssistantSpeakingStateChanged`, `ToolCallRequested` (dispatches to `TutorToolExecutor` and calls `session.submitToolResult(...)`), and `Error` (recoverable errors update status/error; non-recoverable errors trigger `stop()`).
- **Rationale**: Isolating session coroutines in a dedicated `Job` per session guarantees `stop()` cleanly cancels both collectors, disconnects the `RealtimeVoiceSession`, and stops `AudioController` without leaking jobs across restarts.

### 5. Observable `TutorSessionUiState`
- **Decision**: Model `TutorSessionUiState` with:
  - `connectionState: TutorConnectionState` (`DISCONNECTED`, `CONNECTING`, `CONNECTED`, `ERROR`)
  - `isAssistantSpeaking: Boolean`
  - `isUserSpeaking: Boolean`
  - `isMuted: Boolean`
  - `minorIssues: List<MinorIssueFeedback>`
  - `vocabularyNotifications: List<VocabularyActivityNotification>`
  - `errorMessage: String?`
- **Rationale**: Captures all state required by the live tutor screen without coupling to Compose types. Starting a new session resets `minorIssues`, `vocabularyNotifications`, and `errorMessage`.

## Risks / Trade-offs

- **Term matching in `log_vocabulary_practice`**: The model passes `term` as a string rather than a database UUID. → Mitigation: `TutorVocabularyPort.recordPracticeByTerm` normalizes (`trim().lowercase()`) to match `VocabularyItem.normalizedTerm`, which is already indexed/unique per `targetLanguage` in `VocabularyDao`.
- **Concurrent `stop()` during tool execution**: A tool call could still be in flight when the user stops the session. → Mitigation: Tool execution runs inside the session coroutine scope, so `stop()` cancels in-flight tool work or ignores `submitToolResult` if the session is already disconnected.
