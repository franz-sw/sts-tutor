# Design

## Context

STS Tutor is a KMP Android-first app structured as feature folders under `shared/src/` (`livetutor`, `vocabulary`, `settings`, `core`) using Kotlin Toolchain (`module.yaml`), Compose Multiplatform, Navigation 3, Koin Kotlin DSL, Ktor Client, DataStore Preferences, Android Keystore (`SecureCredentialStore`), and Room 3. Features never import other features directly; cross-feature dependencies are bridged via domain ports in `shared/src/core/di/AppModule.kt` and navigation callbacks in `shared/src/App.kt`.

See `proposal.md` for motivation and scope, and `specs/` for behavioral requirements.

## Goals / Non-Goals

**Goals:**
- Keep the new **Chat** feature strictly isolated in `shared/src/chat/{domain,data,presentation,di}/` and `shared/src@android/chat/{data,di}/`, bridging to `settings` and `vocabulary` only through domain ports in `AppModule`.
- Make Live Tutor and Chat completely independent in setup, API keys, prompts, and readiness.
- Use provider-agnostic domain contracts for STT, Agent LLM, and TTS so future providers (e.g., direct OpenAI Whisper/TTS, ElevenLabs direct, Deepgram direct) can be added without touching Chat domain or presentation code.
- Guarantee clean audio-file lifecycle management for both permanent and ephemeral sessions.

**Non-Goals:**
- Streaming partial TTS audio chunks before the agent finishes generating its JSON reply (turn-based async voice messages are sufficient and simpler).
- Modifying `iosApp/` or implementing iOS audio recording/playback (keep `src@ios/` stubs only where `expect`/`actual` is required, matching `livetutor`).
- Changing Live Tutor's existing WebSocket protocol, prompt, or session summarization behavior.
- Adding usage-duration tracking for Chat in `Settings -> Stats` (can be added in a future change).

## Decisions

### 1. Feature Slice & Cross-Feature Port Boundaries
- **Decision**: Create `shared/src/chat/{domain,data,presentation,di}/` and `shared/src@android/chat/{data,di}/`, mirroring `livetutor`. Define `ChatSettingsPort` and `ChatVocabularyPort` in `chat/domain/`, and wire their adapters in `shared/src/core/di/AppModule.kt`. Register `androidChatModule` in `androidApp/src/MainActivity.kt`.
- **Rationale**: Preserves the repository's strict no-cross-feature-imports rule while reusing `SettingsRepository`, `SecureCredentialStore`, and `VocabularyRepository`.
- **Alternative considered**: Placing Chat inside `livetutor/` to share ports. Rejected because Live Tutor (full-duplex WebSocket streaming) and Chat (turn-based HTTP STT -> LLM -> TTS + persistent message bubbles) have distinct lifecycles, prompts, and audio engines.

### 2. Provider-Agnostic Pipeline & OpenRouter / OpenAI-xAI Adapters
- **Decision**: Define three domain interfaces in `chat/domain/`:
  - `SpeechToTextProvider` (`transcribe(audioBytes, format, language, model, apiKey): Result<String>`)
  - `ChatAgentProvider` (`generateTurn(systemPrompt, history, userMessage, model, apiKey): Result<ChatAgentResponse>`)
  - `TextToSpeechProvider` (`synthesize(text, voiceId, language, model, apiKey): Result<ByteArray>`)
  Implement:
  - `OpenRouterSttProvider`: `POST https://openrouter.ai/api/v1/audio/transcriptions` with JSON body `{ "model": ..., "input_audio": { "data": "<base64>", "format": "m4a" }, "language": "<iso-639-1>" }`.
  - `OpenRouterTtsProvider`: `POST https://openrouter.ai/api/v1/audio/speech` with JSON body `{ "model": ..., "input": "<reply>", "voice": "<voiceId>", "response_format": "mp3", "provider": { "options": { "elevenlabs": { "language_code": "<iso-639-1>" } } } }` returning raw MP3 bytes.
  - `OpenAiCompatibleChatAgentProvider`: `POST` to `https://api.x.ai/v1/chat/completions` (`grok_voice`) or `https://api.openai.com/v1/chat/completions` (`openai_realtime`) using the same provider IDs and chat model lists already defined in the app.
- **Rationale**: OpenRouter's TTS endpoint has no top-level `language` field, so routing ElevenLabs language via `provider.options.elevenlabs.language_code` inside the OpenRouter adapter keeps vendor specifics strictly in `chat/data/`.
- **Alternative considered**: Multipart form upload for STT. Base64 JSON is simpler in Ktor common code without multipart boundary boilerplate and handles typical voice messages well under the 25 MB limit.

### 3. Structured JSON Agent Contract & CEFR Corrections Rule
- **Decision**: `ChatPromptBuilder` constructs a dedicated Chat base system prompt (separate from `TutorPromptBuilder`) plus the optional `chatAdditionalSystemPrompt` and optional vocabulary block. It instructs the Agent LLM to respond with a single JSON object:
  ```json
  {
    "reply": "Natural spoken response in targetLanguage",
    "corrections": ["..."],
    "savedVocabulary": [{ "term": "...", "explanation": "..." }],
    "practicedVocabulary": [{ "term": "...", "contextNote": "..." }]
  }
  ```
  - For `cefrLevel` in `{A1, A2}`, the prompt instructs `corrections` to be written in `userLanguage`.
  - For `cefrLevel` in `{B1, B2, C1, C2}`, the prompt instructs `corrections` to be written in `targetLanguage`.
  - When `includeVocabulary` is `false`, the prompt omits vocabulary instructions and `savedVocabulary`/`practicedVocabulary` are ignored.
  - JSON extraction strips optional markdown code fences (` ```json ... ``` `) before decoding, matching `OpenAiCompatibleSessionSummarizer`.
- **Rationale**: Single-turn JSON avoids multi-round tool-calling latency (which would double wait time before TTS starts) and guarantees `reply` is cleanly separated from `corrections` so TTS never reads corrections aloud.
- **Alternative considered**: OpenAI function/tool calling for corrections and vocabulary. Rejected for Chat because it requires an extra LLM round-trip per turn and adds provider-specific tool-call schema variance.

### 4. Session Persistence & Audio File Storage
- **Decision**: Create a dedicated Room 3 database `ChatDatabase` (`chat.db`) in `shared/src/chat/data/` with two entities:
  - `ChatSessionEntity` (`id`, `title`, `targetLanguage`, `includeVocabulary`, `createdAtEpochMs`, `updatedAtEpochMs`)
  - `ChatMessageEntity` (`id`, `sessionId` FK cascade delete, `role` [USER/AGENT], `inputType` [AUDIO/TEXT], `text`, `correctionsJson`, `audioPath`, `audioDurationMs`, `createdAtEpochMs`)
  Store audio files via `ChatAudioStorage`:
  - Permanent sessions: `context.filesDir/chat_audio/<sessionId>/<messageId>.{m4a|mp3}`.
  - Ephemeral sessions: `context.cacheDir/chat_audio_temp/<sessionId>/<messageId>.{m4a|mp3}`, deleted when leaving the session or on next startup cleanup.
  - Deleting a saved session deletes both the Room row (cascading messages) and the `<sessionId>` directory.
  - Auto-title: on the first user message of a permanent session, normalize whitespace and truncate to ~48 characters (with ellipsis if truncated) to update `ChatSessionEntity.title`.
- **Rationale**: Separate Room DB keeps `chat` decoupled from `vocabulary` and `livetutor` databases; storing audio as files instead of SQLite BLOBs avoids cursor/memory limits and lets Android's `MediaPlayer` play files directly.

### 5. Discrete Android Audio Recording & Playback
- **Decision**: Define `ChatAudioRecorder` and `ChatAudioPlayer` interfaces in `chat/domain/` with Android implementations in `shared/src@android/chat/data/`:
  - `AndroidChatAudioRecorder`: Uses `MediaRecorder` (`MPEG_4` / `AAC`, 16 kHz mono, ~32–64 kbps) to write `.m4a` clips directly to the target file path, measuring duration and supporting `start`, `stop`, and `cancel` (which deletes the partial file). Reuses the existing microphone permission flow (via a Chat-scoped or shared `core` permission requester).
  - `AndroidChatAudioPlayer`: Uses `MediaPlayer` to play local `.m4a` and `.mp3` files, exposing `StateFlow<ChatPlaybackState>` (`playingMessageId`, `isPlaying`, `positionMs`, `durationMs`). Starting playback on a new message automatically stops any currently playing message.
- **Rationale**: `MediaRecorder` AAC/M4A produces small files ideal for permanent storage and is natively supported by both OpenRouter STT (`format: "m4a"`) and Android `MediaPlayer`.
- **Alternative considered**: Reusing `AndroidAudioController` (24 kHz raw PCM full-duplex). Rejected because full-duplex `AudioRecord`/`AudioTrack` is tailored for WebSocket streaming and cannot play MP3 files from TTS.

### 6. Independent Settings, API Keys, and Prompts
- **Decision**: Extend `AppSettings` with Chat fields (`chatSttProviderId`, `chatSttModelName`, `chatTtsProviderId`, `chatTtsModelName`, `chatTtsVoiceId`, `chatAgentProviderId`, `chatAgentModelName`, `chatAutoPlayReplies`, `chatIncludeVocabulary`, `chatSaveSessionPermanently`, `chatAdditionalSystemPrompt`), persisted in `SettingsLocalDataSource` (DataStore).
  - Add `"openrouter"` to `SecureCredentialStore` tracked providers.
  - Compute `SettingsState.isReadyForChat` independently from `SettingsState.isReadyForSession`:
    - `isReadyForChat` requires non-blank `targetLanguage`, `userLanguage`, STT/TTS/Agent provider+model, non-blank `chatTtsVoiceId`, and stored API keys for `chatSttProviderId`, `chatTtsProviderId`, and `chatAgentProviderId`.
  - In `Settings -> Setup`, organize into clear sections: **Languages & CEFR** (shared), **Live Tutor** (STS provider/model/summarization/key + Live readiness), and **Chat** (STT/TTS/Voice ID/Agent/Auto-play/OpenRouter key + Agent key status + Chat readiness). If the Chat Agent provider is xAI or OpenAI, its API key is shared with the existing xAI/OpenAI key in `SecureCredentialStore` so users don't enter it twice, while also allowing entry directly from Chat Setup if Live Tutor isn't configured.
  - In `Settings -> Prompt`, provide a segmented tab/selector switching between **Live Tutor** and **Chat**, each with its own additional system prompt editor (Save / Reset / Clear) and independent prompt history.
- **Rationale**: Keeps Settings cohesive while guaranteeing zero setup coupling between Live Tutor and Chat.

### 7. Dual-Mode Mic Input & Bubble UX
- **Decision**:
  - Bottom bar in active Chat shows **Talk (Mic)** and **Keyboard** icons.
  - **Talk button**: Supports both:
    - **Tap-to-record**: Quick tap (< hold threshold) starts recording and shows an inline recording bar with elapsed timer, Cancel, and Send/Stop buttons.
    - **Press-and-hold**: Holding past the threshold starts recording immediately; releasing sends the clip, while dragging toward Cancel (or tapping Cancel) aborts.
  - **Audio bubble**: Play/pause icon on the left, animated equalizer/waveform bars to the right (animating only when `playingMessageId == message.id && isPlaying`), and `MM:SS` duration + `HH:mm` timestamp underneath.
  - **Agent bubble**: Horizontal divider below the audio row, followed by either bullet-point correction items or a green check icon + `"No corrections"` label.
  - **Long-press transcript**: `combinedClickable(onLongClick = ...)` on audio bubbles toggles `expandedTranscriptIds`, animating the transcript section below via `AnimatedVisibility`.
  - **Auto-play**: When a new agent message finishes TTS and `chatAutoPlayReplies` is `true`, the ViewModel triggers playback of that message automatically.

## Risks / Trade-offs

- **Private ElevenLabs voice ID on OpenRouter** -> If `polm59PrdXp5lKpce2EG` is a private ElevenLabs voice, OpenRouter requires ElevenLabs BYOK configured in the user's OpenRouter account; making `chatTtsVoiceId` editable in Chat Setup lets the user switch to any voice ID without rebuilding the app.
- **Agent LLM occasionally returning invalid JSON or prose around JSON** -> Mitigate by extracting the outermost `{ ... }` block after stripping markdown fences, using a clear schema in `ChatPromptBuilder`, and surfacing a retryable error message if parsing still fails.
- **Audio permission sharing across features** -> `AudioPermissionRequester` currently lives in `livetutor/presentation/`; move or duplicate a small `core` permission helper (or keep a Chat-local expect/actual) to avoid cross-feature imports. Keeping a lightweight `ChatAudioPermissionRequester` in `chat/presentation` (or moving `AudioPermission` to `core`) preserves clean boundaries.
- **Turn latency (STT + LLM + TTS sequential calls)** -> Mitigate by showing clear per-stage progress indicators in the active chat (`Transcribing...` -> `Thinking...` -> `Generating audio...`) and immediately appending the user's audio/text bubble before the pipeline finishes.

## Migration Plan

- All new DataStore keys have safe defaults in `AppSettings`; existing Live Tutor settings and API keys remain unchanged.
- `ChatDatabase` (`chat.db`) is a new Room database with no migration impact on `vocabulary.db` or `session_summaries.db`.
- Bottom navigation bar updates labels to `Live`, `Chat`, `Data`, `Settings`; existing routes (`LiveTutorRoute`, `VocabularyRoute`, `SettingsRoute`) retain their serializable names so saved navigation state remains compatible.
