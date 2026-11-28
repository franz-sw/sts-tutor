# Design

## Context

`STSTutor` is a Kotlin Multiplatform (Android-first) application built with JetBrains Kotlin Toolchain (Amper) and Koin DSL. Currently, `shared/src/livetutor/presentation/LiveTutorScreen.kt` is a placeholder screen, while `shared/src/settings/domain/AppSettings.kt` already stores `providerId` (default `"grok_voice"`) and `modelName` (default `"grok-voice-3.0"`). See `proposal.md` for motivation.

This design establishes two foundational layers inside `livetutor`:
1. The vendor-agnostic speech-to-speech domain contract (`SpeechToSpeechProvider`, `RealtimeVoiceSession`, `VoiceSessionConfig`, `ToolDefinition`, `ToolCallRequest`/`ToolCallResult`, `VoiceSessionEvent`, `ProviderRegistry`).
2. The full-duplex PCM audio pipeline (`AudioController` in `shared/src/` + `AndroidAudioController` in `shared/src@android/`, plus `RECORD_AUDIO` permission handling).

## Goals / Non-Goals

**Goals:**
- Keep `livetutor/domain` and `livetutor/presentation` completely free of vendor-specific types (xAI/Grok, OpenAI, Gemini) and Android APIs.
- Support full-duplex PCM 16-bit mono audio streaming (default 24 kHz, configurable via `AudioFormat`) with low-latency barge-in playback flush.
- Provide clean Koin DSL wiring (`livetutorModule` in `shared/src/` and `androidLiveTutorModule` in `shared/src@android/`) consistent with `settingsModule` / `androidSettingsModule`.
- Enable deterministic unit/integration testing of session lifecycle, events, and tool-calling flows via `FakeSpeechToSpeechProvider` / `FakeRealtimeVoiceSession`.

**Non-Goals:**
- Implementing any concrete vendor WebSocket adapter (e.g., xAI Grok Voice 3.0) — that will be a separate change building on this contract.
- Building the full `LiveTutorViewModel` / `LiveTutorScreen` conversation UI — only the domain/audio/DI foundation and permission helper are in scope here.
- Expanding `shared/src@ios/` beyond keeping KMP common code compilable without Android imports.

## Decisions

### 1. Package placement under `livetutor/`
- **Decision**: Place `SpeechToSpeechProvider`, `RealtimeVoiceSession`, `VoiceSessionConfig`, `AudioFormat`, `ToolDefinition`, `ToolCallRequest`, `ToolCallResult`, `VoiceSessionEvent`, `ProviderRegistry`, `AudioController`, and `AudioPermissionChecker` in `shared/src/livetutor/domain/`. Place `AndroidAudioController` and `AndroidAudioPermissionChecker` in `shared/src@android/livetutor/data/`.
- **Rationale**: `AGENTS.md` specifies feature-based folders (`livetutor/{presentation,domain,data}/`) with no extra `feature/` nesting. Keeping `AudioController` as a domain interface in `livetutor/domain/` allows future `LiveTutorViewModel` / session orchestrators to depend only on `livetutor/domain/`, while `livetutor/data/` (`src@android/`) provides the Android implementation.
- **Alternative considered**: Putting `AudioController` in `core/audio/`. Rejected because `livetutor` is currently the only feature using real-time voice audio; it can be promoted to `core/` later if a second feature requires it.

### 2. JSON Schema representation in `ToolDefinition`
- **Decision**: Represent `ToolDefinition.parameters` as `kotlinx.serialization.json.JsonObject` (and `ToolCallRequest.argumentsJson` / `ToolCallResult.outputJson` as `String` or `JsonObject` — using `String` for raw JSON payloads in `ToolCallRequest`/`ToolCallResult` and `JsonObject` for `ToolDefinition.parameters`).
- **Rationale**: `kotlinx.serialization.json` is already in `shared/module.yaml` (`$kotlin.serialization.json`). Using `JsonObject` for `ToolDefinition.parameters` guarantees structurally valid JSON Schema objects at compile time, while raw JSON strings for `argumentsJson` and `outputJson` avoid unnecessary parse/re-serialize overhead across vendor adapters.
- **Alternative considered**: Untyped `Map<String, Any>` (problematic in KMP/serialization) or raw `String` for `parameters` (error-prone).

### 3. `VoiceSessionEvent` modeling & `Flow` semantics
- **Decision**: Model `VoiceSessionEvent` as a `sealed interface` in `livetutor/domain/`:
  - `data object Connected : VoiceSessionEvent`
  - `data class Disconnected(val reason: String? = null) : VoiceSessionEvent`
  - `data class AudioOutputChunk(val pcmBytes: ByteArray) : VoiceSessionEvent` (with custom `equals`/`hashCode` or wrapper if needed, noting `ByteArray` reference equality)
  - `data object UserSpeechStarted : VoiceSessionEvent`
  - `data object UserSpeechStopped : VoiceSessionEvent`
  - `data class AssistantSpeakingStateChanged(val isSpeaking: Boolean) : VoiceSessionEvent`
  - `data class ToolCallRequested(val request: ToolCallRequest) : VoiceSessionEvent`
  - `data class Error(val message: String, val isRecoverable: Boolean = true, val cause: Throwable? = null) : VoiceSessionEvent`
- **Rationale**: Covers all lifecycle, VAD, audio streaming, tool-calling, and error states required by Grok Voice, OpenAI Realtime, and Gemini Live without leaking vendor event names.
- **Note**: `RealtimeVoiceSession.events` is exposed as a hot `Flow<VoiceSessionEvent>` (backed by `MutableSharedFlow` with sufficient `extraBufferCapacity` so audio chunks do not drop or block producers).

### 4. `ProviderRegistry` design
- **Decision**: Define `ProviderRegistry` as an interface + default implementation (`DefaultProviderRegistry(providers: List<SpeechToSpeechProvider>)`) in `livetutor/domain/`.
  - `fun getProvider(providerId: String): SpeechToSpeechProvider?`
  - `fun requireProvider(providerId: String): SpeechToSpeechProvider` (throws `IllegalArgumentException` if missing)
  - `fun availableProviders(): List<SpeechToSpeechProvider>`
- **Rationale**: In Koin, `getAll<SpeechToSpeechProvider>()` (or explicit binding list) can populate `DefaultProviderRegistry` so adding a new provider only requires registering its `SpeechToSpeechProvider` binding in Koin.

### 5. `AudioController` & Android full-duplex pipeline
- **Decision**:
  - `AudioController` interface:
    - `val isMuted: StateFlow<Boolean>`
    - `fun startCapture(format: AudioFormat): Flow<ByteArray>` (or `suspend fun startCapture(...)` + `audioInputChunks: Flow<ByteArray>` — using `fun startCapture(format: AudioFormat): Flow<ByteArray>` as a cold/managed flow or explicit `startCapture` + `stopCapture` + `capturedAudio: Flow<ByteArray>`; `startCapture(format): Flow<ByteArray>` with `callbackFlow` or `Channel`-backed `Flow` ties capture lifecycle to collection or explicit `stop()`). Actually, explicit `start(format: AudioFormat)` + `stop()` + `capturedChunks: Flow<ByteArray>` + `playAudioChunk(pcmBytes: ByteArray)` + `flushPlayback()` + `setMuted(muted: Boolean)` is cleaner for a long-lived full-duplex session where capture and playback share an `AudioFormat` and lifecycle! Let's also allow `AudioController` to configure both `AudioRecord` and `AudioTrack` in `start(format)` and tear down both in `stop()`.
  - Android `AudioRecord` setup:
    - `MediaRecorder.AudioSource.VOICE_COMMUNICATION`
    - `AudioFormat.CHANNEL_IN_MONO`, `AudioFormat.ENCODING_PCM_16BIT`
    - Attach `AcousticEchoCanceler.create(audioRecord.audioSessionId)` if `AcousticEchoCanceler.isAvailable()`
    - Attach `NoiseSuppressor.create(audioRecord.audioSessionId)` if `NoiseSuppressor.isAvailable()`
    - Run read loop on `Dispatchers.IO` yielding `ByteArray` chunks into a `Channel`/`MutableSharedFlow`; when `isMuted.value` is true, either skip emitting or emit silence (skipping emission saves bandwidth and avoids triggering server VAD).
  - Android `AudioTrack` setup:
    - `AudioAttributes` with `USAGE_VOICE_COMMUNICATION` and `CONTENT_TYPE_SPEECH`
    - `AudioFormat` with `CHANNEL_OUT_MONO`, `ENCODING_PCM_16BIT`, matching `format.sampleRateHz`
    - `AudioTrack.MODE_STREAM`, `AudioTrack.PERFORMANCE_MODE_LOW_LATENCY` (API 26+; check `minSdk` or guard with `Build.VERSION.SDK_INT >= Build.VERSION_CODES.O`)
    - Dedicated playback coroutine consuming a `Channel<ByteArray>` so `playAudioChunk` never blocks the caller/event collector.
    - `flushPlayback()` clears the pending `Channel`, calls `audioTrack.pause()`, `audioTrack.flush()`, and `audioTrack.play()` to immediately silence buffered audio on barge-in.

### 6. Android `RECORD_AUDIO` runtime permission handling
- **Decision**:
  - Declare `<uses-permission android:name="android.permission.RECORD_AUDIO" />` in `androidApp/src/AndroidManifest.xml`.
  - Define a lightweight KMP `AudioPermissionState` (`Granted`, `Denied`, `PermanentlyDenied`) and `AudioPermissionChecker` in `livetutor/domain/` (implemented in `src@android/` via `ContextCompat.checkSelfPermission`), plus a Compose `rememberAudioPermissionRequester()` helper in `src@android/livetutor/presentation/` (using `ActivityResultContracts.RequestPermission()` from `androidx.activity:activity-compose`, which is already available or can be added to `shared/module.yaml` `dependencies@android` if needed).
  - In `AndroidAudioController.start()`, verify `RECORD_AUDIO` is granted before constructing `AudioRecord`, throwing a typed `AudioPermissionDeniedException` (or returning a `Result`) rather than crashing with `SecurityException`.

## Risks / Trade-offs

- **Hardware AEC/NS availability varies by Android OEM** → `AcousticEchoCanceler.isAvailable()` and `NoiseSuppressor.isAvailable()` are checked at runtime, wrapped in `try/catch`, and treated as best-effort enhancements; `VOICE_COMMUNICATION` also enables platform-level echo routing.
- **Buffer underruns vs. latency on `AudioTrack`** → Using `maxOf(minBufferSize, frameSize * 2)` with `PERFORMANCE_MODE_LOW_LATENCY` balances low barge-in latency with smooth playback; `flushPlayback()` resets the `AudioTrack` cleanly without recreating it.
- **`SharedFlow` backpressure on audio chunks** → Use `extraBufferCapacity` + `BufferOverflow.DROP_OLDEST` on capture/event flows or `Channel.UNLIMITED`/`BUFFERED` for playback so slow consumers do not stall real-time audio threads.
