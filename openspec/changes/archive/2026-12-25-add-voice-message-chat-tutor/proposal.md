# Proposal

## Why

Real-time full-duplex voice sessions are great for spontaneous speaking, but learners also benefit from an asynchronous, voice-message-style chat tutor where they can think before speaking or typing, replay tutor audio at their own pace, inspect written corrections alongside each reply, and optionally keep permanent conversation histories. Adding an independent voice-message **Chat** tutor alongside Live Tutor enables this workflow without requiring Live Tutor setup (and vice versa).

## What Changes

- Add a new **Chat** feature slice (`shared/src/chat/{presentation,domain,data}/` and `shared/src@android/chat/data/`) implementing an asynchronous voice-message and text tutoring experience.
- Update the bottom navigation bar to four top-level destinations: **Live**, **Chat**, **Data**, and **Settings** (adding `ChatRoute` and `chatEntries`).
- Implement a provider-agnostic STT -> Agent LLM -> TTS pipeline:
  - **OpenRouter STT** (`/api/v1/audio/transcriptions`) with initial models `elevenlabs/scribe-v3` and `deepgram/nova-3`, passing the target language ISO code for transcription accuracy.
  - **Agent LLM** using the app's existing OpenAI and xAI/Grok chat models via chat completions, driven by a dedicated Chat top-level system prompt (in code) plus a separate editable Chat additional prompt, returning structured JSON with the spoken reply, CEFR-calibrated corrections (user native language for `A1`–`A2`, target language from `B1`–`C2`), and optional vocabulary actions.
  - **OpenRouter TTS** (`/api/v1/audio/speech`) with initial models `elevenlabs/eleven-flash-v2.5` and `elevenlabs/eleven-v4-turbo`, default voice ID `polm59PrdXp5lKpce2EG` (editable in Settings), and `provider.options.elevenlabs.language_code` set to the target language.
- Add local Room persistence and app-private audio file storage for permanently saved Chat sessions (auto-titled from the first user message snippet), while keeping non-permanent sessions ephemeral and cleaning up audio files on discard or deletion.
- Build the Chat UI with a pre-session lobby (Include vocabulary toggle, Save session permanently toggle, scrollable previous sessions list, and New Session button) that transitions into a bubble-based chat with play/pause + sound animation + duration/timestamp audio bubbles, below-divider corrections or green check `"No corrections"` indicator, animated long-press transcript expansion, dual-mode mic input (tap-to-record/stop and press-and-hold) + keyboard input, and configurable auto-play (default on).
- Extend **Settings** (`Setup` and `Prompt`) with independent Chat provider/model/voice/auto-play/API-key settings, separate Chat additional system prompt + history, and independent Live vs. Chat readiness states.

## Capabilities

### New Capabilities
- `chat-tutor-pipeline`: Provider-agnostic STT, Agent LLM, and TTS turn orchestration for Chat tutoring, including OpenRouter STT/TTS adapters, OpenAI/xAI chat agent adapter, dedicated Chat system prompt + structured JSON corrections/vocabulary integration.
- `chat-tutor-sessions`: Room persistence and app-private audio clip storage for saved and ephemeral Chat sessions, plus discrete audio clip recording and playback on Android.
- `chat-tutor-ui`: Compose Multiplatform Chat lobby and active bubble conversation UI with audio player bubbles, correction cards, long-press animated transcript reveal, dual-mode voice recording, keyboard input, and auto-play.

### Modified Capabilities
- `app-navigation-shell`: Expand top-level navigation from three to four destinations (`Live`, `Chat`, `Data`, `Settings`) with `ChatRoute` and `chatEntries`.
- `tutor-settings`: Add independent Chat configuration (STT, TTS, voice ID, Agent provider/model, OpenRouter API key, auto-play toggle, separate Chat additional system prompt and history) and independent readiness calculation for Live Tutor and Chat.

## Impact

- **Modules & packages**: New `shared/src/chat/{domain,data,presentation,di}/` and `shared/src@android/chat/{data,di}/` folders; updates to `shared/src/App.kt`, `shared/src/core/presentation/navigation/AppRoutes.kt`, `shared/src/core/di/AppModule.kt`, `shared/src/settings/`, `shared/src@android/settings/`, and `androidApp/src/MainActivity.kt`.
- **Persistence**: New Room database (e.g., `ChatDatabase`) for `chat_sessions` and `chat_messages`, plus app-private audio storage directory on Android; new DataStore preference keys for Chat settings and Chat prompt/history; `"openrouter"` credential key in `SecureCredentialStore`.
- **External APIs**: OpenRouter `/api/v1/audio/transcriptions` (STT) and `/api/v1/audio/speech` (TTS), plus existing OpenAI and xAI `/v1/chat/completions` endpoints.
- **No new Gradle files or build-system changes**: Uses existing Kotlin Toolchain (`module.yaml`) dependencies (Ktor, Room 3, Compose Multiplatform, Koin, kotlinx.serialization, kotlinx.datetime).
