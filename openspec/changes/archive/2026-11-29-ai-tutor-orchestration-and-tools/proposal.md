# Proposal

## Why

The project now has the independent building blocks for live voice tutoring—settings and credential storage, full-duplex audio and a vendor-agnostic `SpeechToSpeechProvider` contract, and SQLite-backed vocabulary reinforcement—but nothing connects them into an actual AI language-tutoring session. Without an orchestration layer, pedagogical system instructions, and tool-call handlers, the live voice session cannot adapt to the user's CEFR level, track unknown or practiced vocabulary, or deliver non-intrusive visual feedback for minor errors.

## What Changes

- Introduce `TutorSessionController` in `shared/src/` to orchestrate session startup, active audio/provider event bridging, mute control, teardown, and reactive `TutorSessionUiState` emission across settings, credentials, vocabulary, audio, and speech-to-speech provider dependencies.
- Introduce `TutorPromptBuilder` to dynamically construct CEFR-calibrated (`A1`–`C2`) system instructions incorporating target language, user native language, pedagogical conversation/error-correction rules, and active/due maintenance vocabulary.
- Define and wire three vendor-agnostic tool schemas and handlers:
  - `save_unknown_vocabulary(term, explanation, context)`
  - `log_vocabulary_practice(term, contextNote)`
  - `report_minor_issue(userUtterance, correctedUtterance, explanationInUserLanguage, category)`
- Define `TutorSessionUiState`, `MinorIssueFeedback`, and `VocabularyActivityNotification` models for observable UI consumption.
- Add end-to-end unit tests using `FakeSpeechToSpeechProvider` (and fake audio/settings/vocabulary doubles) verifying session orchestration, prompt generation, and all three tool-call flows.

## Capabilities

### New Capabilities
- `ai-tutor-session-orchestration`: Lifecycle orchestration of a live AI tutor session (`TutorSessionController`), bridging audio, provider events, settings/credentials, and vocabulary into `TutorSessionUiState` with connection, speaking/listening, mute, minor-issue feedback, and vocabulary activity notifications.
- `ai-tutor-prompt-and-tools`: Dynamic CEFR-calibrated pedagogical prompt generation (`TutorPromptBuilder`) and tool schemas/handlers for `save_unknown_vocabulary`, `log_vocabulary_practice`, and `report_minor_issue`.

### Modified Capabilities
<!-- None: existing provider, audio, settings, and vocabulary contracts remain unchanged. -->

## Impact

- **Code**: `shared/src/livetutor/domain/`, `shared/src/core/di/AppModule.kt`, `shared/src/livetutor/di/LiveTutorModule.kt`, and `shared/test/livetutor/` (no `livetutor` UI screen changes in this change; UI presentation will consume `TutorSessionUiState` in a subsequent change).
- **Architecture**: Preserves feature isolation in `shared/src/` by defining narrow cross-feature port interfaces in `livetutor/domain/` (or bridging in `core/di/AppModule.kt`) so `livetutor` does not directly import `settings` or `vocabulary` internals.
- **Dependencies**: No new external dependencies or build system changes.
