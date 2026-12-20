# Tasks

## 1. Settings & Provider Summarization Model Catalog

- [x] 1.1 Extend `AppSettings`, `SettingsState`, `TutorSessionSettings`, `SettingsLocalDataSource`, `SettingsRepository`, and `TutorSettingsPort` with `useAdditionalSystemPrompt` (default `true`) and `summarizationModelName`, and verify unit tests for defaults, persistence, and toggle updates pass via `.\kotlin.bat test`.
- [x] 1.2 Extend `SpeechToSpeechProvider`, `ProviderCatalog`, and `RegistryProviderCatalog` with `supportedSummarizationModels` and `defaultSummarizationModelName` (including Grok `grok-4.7`, `grok-4.6`, `grok-4.5`, `grok-4.3`, `grok-4.20-non-reasoning`, `grok-4.20-reasoning` and OpenAI `gpt-5.4-mini`, `gpt-5.4`, `gpt-6.3-astra`, `gpt-6.2-sol`, `gpt-6-luna`), and verify provider-switch model reset unit tests pass.
- [x] 1.3 Add `SummarizationModel` picker state, actions, and `Summarization Model` row + picker dialog in `SettingsViewModel`, `SettingsUiState`, `SettingsAction`, and `SettingsSetupScreen`, and verify `SettingsViewModel` unit tests pass.

## 2. Transcript Capture in Realtime Providers

- [x] 2.1 Add `TranscriptRole` (`USER`, `ASSISTANT`) and `VoiceSessionEvent.TranscriptReceived` to `shared/src/livetutor/domain/VoiceSessionEvent.kt` and update `FakeRealtimeVoiceSession` in tests; verify compilation with `.\kotlin.bat check`.
- [x] 2.2 Update `GrokRealtimeProtocol` and `GrokRealtimeSession` to parse completed user and assistant transcript events into `VoiceSessionEvent.TranscriptReceived`, and verify unit tests for Grok transcript parsing and event emission pass.
- [x] 2.3 Update `OpenAiRealtimeProtocol` and `OpenAiRealtimeSession` to configure `input_audio_transcription` in `session.update` and parse completed user and assistant transcript events into `VoiceSessionEvent.TranscriptReceived`, and verify unit tests for OpenAI transcript parsing and event emission pass.

## 3. Session Summary Persistence & Text LLM Summarizer

- [x] 3.1 Define `SessionSummary`, `TranscriptTurn`, `SessionSummaryRepository`, and `SessionSummarizer` domain contracts in `shared/src/livetutor/domain/`, and verify compilation with `.\kotlin.bat check`.
- [x] 3.2 Implement `SessionSummaryEntity`, `SessionSummaryDao` (with `@Transaction` insert + prune to keep the 50 newest entries and `observeByTargetLanguage`), `SessionSummaryDatabase` (with Android/expect-actual builder), and `SessionSummaryRepositoryImpl` in `shared/src/livetutor/data/`, and verify unit tests for 50-item pruning and language filtering pass.
- [x] 3.3 Implement `OpenAiCompatibleSessionSummarizer` in `shared/src/livetutor/data/` using Ktor `HttpClient` against `/v1/chat/completions` for Grok and OpenAI to generate target-language `topic` and `summary` JSON, and verify unit tests (success, fenced JSON, HTTP/auth/parse errors) pass with `.\kotlin.bat test`.

## 4. Prompt Builder & Session Orchestration

- [x] 4.1 Update `TutorPromptBuilder` to honor `useAdditionalSystemPrompt` and append optional `previousSessionSummary` after base and additional prompts with `"In the last session, the following was discussed:"`, and verify `TutorPromptBuilder` unit tests pass.
- [x] 4.2 Update `TutorSessionController` and `TutorSessionUiState` to accumulate `TranscriptTurn`s, expose `isFinalizingTranscript` / `hasEndedSession` / `canSummarize` across a bounded stop grace window, accept `previousSessionSummary` in `start()`, and wire `LiveTutorModule` Koin bindings; verify `TutorSessionController` unit tests pass.

## 5. Live Tutor Presentation & UI

- [x] 5.1 Update `LiveTutorUiState`, `LiveTutorAction`, and `LiveTutorViewModel` to manage `useAdditionalSystemPrompt` toggling, `SummarizeSession` (loading during finalization/generation, error state, saving to `SessionSummaryRepository`), `savedSummaries` filtered by `targetLanguage`, and `selectedPreviousSummary` selection/clearing; verify `LiveTutorViewModel` unit tests pass.
- [x] 5.2 Update `LiveTutorScreen` to render the vertically stacked, left-aligned `Use additional prompt` checkbox below `Include vocabulary in this session`, the post-session `Summarize Session` button with loading/error states, and the pre-session previous-session selector button / truncated summary card with `ModalBottomSheet` picker; verify full build and unit suite pass via `.\kotlin.bat check`.
