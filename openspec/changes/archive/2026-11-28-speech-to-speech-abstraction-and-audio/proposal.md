# Proposal

## Why

STSTutor's core tutoring experience depends on low-latency, full-duplex voice conversations with a speech-to-speech AI model, while remaining decoupled from any single vendor protocol (such as xAI Grok Voice, OpenAI Realtime, or Gemini Live). Establishing the provider-agnostic voice session contract, provider registry, and Android full-duplex audio pipeline now creates the foundational boundary required before implementing concrete vendor adapters and live tutoring session orchestration.

## What Changes

- Define a vendor-agnostic Kotlin Multiplatform (KMP) speech-to-speech contract in `shared/src/` under `livetutor/domain/`:
  - `SpeechToSpeechProvider` (`id`, `displayName`, `createSession(config): RealtimeVoiceSession`)
  - `VoiceSessionConfig` (`modelName`, `apiKey`, `systemInstructions`, `voiceId`, `audioFormat`, `tools: List<ToolDefinition>`)
  - `ToolDefinition` (`name`, `description`, JSON Schema `parameters`), `ToolCallRequest`, and `ToolCallResult` models
  - `RealtimeVoiceSession` lifecycle (`connect()`, `disconnect()`, `sendAudioChunk(ByteArray)`, `submitToolResult(ToolCallResult)`, `interrupt()`, and reactive `events: Flow<VoiceSessionEvent>`)
  - `ProviderRegistry` to resolve active providers by `providerId` without coupling presentation or domain logic to any vendor
- Define a KMP `AudioController` interface for capturing microphone PCM chunks, playing incoming PCM chunks, muting/unmuting capture, and flushing playback buffers on barge-in interruption, plus a KMP `AudioPermissionState` / permission-request abstraction.
- Implement `AudioController` on Android (`shared/src@android/`) using:
  - `AudioRecord` with `MediaRecorder.AudioSource.VOICE_COMMUNICATION` and hardware `AcousticEchoCanceler` / `NoiseSuppressor` when available
  - `AudioTrack` in low-latency streaming mode with immediate buffer flush on interruption
  - Clean `RECORD_AUDIO` runtime permission declaration (`AndroidManifest.xml`) and handling (`androidApp/` / `shared/src@android/`)
- Provide Koin DI wiring for the registry and Android audio controller, plus a deterministic fake/mock `SpeechToSpeechProvider` for unit and integration testing of session lifecycles and tool-calling flows.

## Capabilities

### New Capabilities
- `speech-to-speech-provider`: Vendor-agnostic KMP contract for real-time speech-to-speech sessions, tool definitions/calls, reactive session events, `ProviderRegistry` resolution, and a deterministic fake provider for testing.
- `full-duplex-audio`: KMP `AudioController` contract for PCM capture/playback with mute and barge-in flush, Android `AudioRecord`/`AudioTrack` implementation with hardware echo cancellation/noise suppression, and `RECORD_AUDIO` runtime permission handling.

### Modified Capabilities
<!-- None: existing specs (`project-foundation`, `app-navigation-shell`) do not change requirements. -->

## Impact

- `shared/src/livetutor/domain/`: New speech-to-speech provider, session, tool, audio controller, and registry contracts.
- `shared/src/livetutor/di/` & `shared/src/core/di/AppModule.kt`: Koin module registration for `ProviderRegistry` and `livetutorModule`.
- `shared/src@android/livetutor/data/` & `shared/src@android/livetutor/di/`: Android `AudioController` implementation and Android Koin module.
- `androidApp/src/AndroidManifest.xml` & `androidApp/src/MainActivity.kt`: `RECORD_AUDIO` permission declaration and Koin module wiring.
- `shared/test/livetutor/`: Fake `SpeechToSpeechProvider` / `RealtimeVoiceSession` and unit/integration tests for session lifecycle, tool calling, and registry resolution.
