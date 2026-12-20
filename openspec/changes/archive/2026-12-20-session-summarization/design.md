# Design

## Context

`STSTutor` is a KMP Android-first app structured into feature folders (`livetutor`, `vocabulary`, `settings`) under `shared/src/` that communicate only through domain ports. Currently:
- `GrokRealtimeSession` and `OpenAiRealtimeSession` stream audio and tool calls over WebSockets, without emitting text transcripts.
- `TutorSessionController` orchestrates session lifecycle and tears down the WebSocket immediately on `stop()`.
- `TutorPromptBuilder` appends `additionalSystemPrompt` unconditionally when non-blank.
- `LiveTutorScreen` renders a single `Include vocabulary in this session` checkbox when idle, and a static hint text in the `Minor Feedback` area when no minor issues are present.
- `SettingsSetupScreen` lets users pick a speech-to-speech provider and voice model via `ProviderCatalog`.

See `proposal.md` for motivation and `specs/` for behavioral requirements.

## Goals / Non-Goals

**Goals:**
- Capture user and assistant speech transcripts cleanly behind the vendor-agnostic `VoiceSessionEvent` contract.
- Generate a target-language `topic` and `summary` after a session ends using a separate text LLM from the same active provider.
- Retain the last 50 summarized sessions in local Room storage without coupling `livetutor` to `vocabulary`.
- Allow selecting a target-language previous session via a bottom sheet before starting, displaying it truncated in the hints area, and injecting it at the end of the system prompt.
- Expose a per-provider **Summarization Model** picker in Settings -> Setup and a **Use additional prompt** checkbox on Live Tutor.

**Non-Goals:**
- Displaying a full live chat transcript during voice sessions.
- Cross-device backup/sync of session summaries.
- iOS platform implementations beyond keeping `shared/src/` KMP-compatible.

## Decisions

### 1. Transcript Capture via `VoiceSessionEvent`
- **Choice**: Add `data class TranscriptReceived(val role: TranscriptRole, val text: String) : VoiceSessionEvent` (with `enum class TranscriptRole { USER, ASSISTANT }`) in `livetutor/domain/`.
- **Grok & OpenAI protocols**:
  - Enable input audio transcription in `session.update` where required (OpenAI: `input_audio_transcription`, Grok: `transcription` config).
  - Parse `conversation.item.input_audio_transcription.completed` -> `TranscriptRole.USER` and `response.output_audio_transcript.done` / `response.audio_transcript.done` -> `TranscriptRole.ASSISTANT`.
- **Alternative considered**: Reusing the active STS WebSocket at session end with a text-only `response.create` to summarize directly. Rejected because keeping a realtime WebSocket alive while the user decides whether to summarize is fragile, fails on unexpected drops, and uses expensive realtime audio models for text summarization.

### 2. Graceful Transcript Finalization on Session End
- **Choice**: When `TutorSessionController.stop()` is called after a connected session, if the session had recent speech activity, `TutorSessionController` sets `isFinalizingTranscript = true` and waits up to a short bounded grace window (e.g., `1500 ms`, cancelling early as soon as a pending transcript arrives or if no speech occurred) before closing the WebSocket.
- **UI**: The post-session **Summarize Session** button is shown whenever a session ends (`hasEndedSession`), displays a loading indicator while `isFinalizingTranscript || isSummarizing`, and becomes enabled once transcripts are ready (or disables/errors if no transcript turns were captured).

### 3. OpenAI-Compatible REST Summarizer
- **Choice**: Define `SessionSummarizer` in `livetutor/domain/` and implement `OpenAiCompatibleSessionSummarizer` in `livetutor/data/` using Ktor `HttpClient`.
- **Rationale**: Both xAI (`https://api.x.ai/v1/chat/completions`) and OpenAI (`https://api.openai.com/v1/chat/completions`) use the same Chat Completions JSON schema and Bearer API key already stored per provider. The prompt instructs the model to return JSON `{ "topic": "...", "summary": "..." }` in `targetLanguage`.
- **Error handling**: Network, HTTP, auth, or JSON parse failures return a `Result.failure` / typed error surfaced in `LiveTutorUiState.summarizationError` without saving to the database.

### 4. Dedicated Room Database in `livetutor/data/`
- **Choice**: Create `SessionSummaryDatabase` (Room 3) with `SessionSummaryEntity` (`id`, `targetLanguage`, `topic`, `summary`, `createdAtEpochMs`) and `SessionSummaryDao` inside `livetutor/data/` rather than adding a table to `VocabularyDatabase`.
- **Rationale**: Preserves strict feature isolation (`livetutor` never imports `vocabulary` data classes) and avoids migrating `VocabularyDatabase`.
- **Retention**: `SessionSummaryDao` executes an `@Transaction` on insert that inserts the new summary and deletes rows not in `SELECT id FROM session_summaries ORDER BY createdAtEpochMs DESC LIMIT 50`.

### 5. Summarization Model Catalog & Settings
- **Choice**: Extend `SpeechToSpeechProvider` / `ProviderCatalog` with `supportedSummarizationModels` and `defaultSummarizationModelName`:
  - `grok_voice`: `grok-4.7` (default), `grok-4.6`, `grok-4.5`, `grok-4.3`, `grok-4.20-non-reasoning`, `grok-4.20-reasoning`.
  - `openai_realtime`: `gpt-5.4-mini` (default), `gpt-5.4`, `gpt-6.3-astra`, `gpt-6.2-sol`, `gpt-6-luna`.
- Persist `summarizationModelName` and `useAdditionalSystemPrompt` (default `true`) in `SettingsLocalDataSource`. Switching providers resets `summarizationModelName` to the new provider's default if the current model is not in that provider's list.

### 6. Pre-Session UI & Prompt Assembly
- **Checkboxes**: Place `Include vocabulary in this session` and `Use additional prompt` inside a `Column` of `Row`s in `VoiceStatusSection` (when `!isActiveSession`) so both checkboxes align vertically on their left edge.
- **Previous Session Selector**: In the `Minor Feedback` area when `!isActiveSession && visibleMinorIssues.isEmpty()`, show an `OutlinedButton` ("Select previous session") or, when selected, a `CustomElevatedCard` showing `topic` and `summary` (`maxLines = 3`, `TextOverflow.Ellipsis`) with `Change` and `Clear` actions. Tapping opens a `ModalBottomSheet` populated from `SessionSummaryRepository.observeByTargetLanguage(targetLanguage)`.
- **Prompt Order (`TutorPromptBuilder`)**:
  1. `basePrompt`
  2. `additionalSystemPrompt` (only if `useAdditionalSystemPrompt && additionalSystemPrompt.isNotBlank()`)
  3. `"In the last session, the following was discussed:\n$previousSessionSummary"` (only if `!previousSessionSummary.isNullOrBlank()`)

## Risks / Trade-offs

- **In-flight transcript timing** -> A bounded `1500 ms` grace window on `stop()` captures nearly all trailing ASR events without making disconnect feel sluggish; if ASR fails or times out, existing captured turns are still available.
- **Target-language JSON adherence** -> Prompting for strict JSON `{ "topic", "summary" }` with a fallback parser (extracting JSON block if wrapped in markdown fences) mitigates formatting variance across models.
- **Model ID evolution** -> Keeping model lists in `ProviderCatalog` / provider implementations makes future model updates a single-list change.
