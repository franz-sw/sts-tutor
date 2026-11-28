# Tasks

## 1. Speech-to-Speech Provider & Registry Contract

- [x] 1.1 Define `AudioFormat`, `ToolDefinition`, `ToolCallRequest`, `ToolCallResult`, and `VoiceSessionConfig` in `shared/src/livetutor/domain/` and verify `.\kotlin.bat check` compiles shared code cleanly.
- [x] 1.2 Define `VoiceSessionEvent` sealed hierarchy (`Connected`, `Disconnected`, `AudioOutputChunk`, `UserSpeechStarted`, `UserSpeechStopped`, `AssistantSpeakingStateChanged`, `ToolCallRequested`, `Error`), `RealtimeVoiceSession`, and `SpeechToSpeechProvider` in `shared/src/livetutor/domain/` and verify `.\kotlin.bat check` passes.
- [x] 1.3 Define `ProviderRegistry` and `DefaultProviderRegistry` in `shared/src/livetutor/domain/` and add unit tests in `shared/test/livetutor/domain/ProviderRegistryTest.kt` verifying lookup by `providerId`, missing-provider behavior, and `availableProviders()`.

## 2. Fake Provider & Session Lifecycle Verification

- [x] 2.1 Implement `FakeSpeechToSpeechProvider` and `FakeRealtimeVoiceSession` in `shared/test/livetutor/fakes/` supporting deterministic simulation of connection, audio chunks, speech state events, tool call requests, tool result recording, interruption, and errors.
- [x] 2.2 Add unit/integration tests in `shared/test/livetutor/domain/FakeRealtimeVoiceSessionTest.kt` covering connect/disconnect lifecycle, audio streaming, barge-in `interrupt()`, tool-call request/result round-trip, and error emission; verify with `.\kotlin.bat test`.

## 3. KMP Audio Contract & Android Full-Duplex Pipeline

- [x] 3.1 Define `AudioController`, `AudioPermissionState`, `AudioPermissionChecker`, and `AudioPermissionDeniedException` in `shared/src/livetutor/domain/` and verify `.\kotlin.bat check` passes.
- [x] 3.2 Add `<uses-permission android:name="android.permission.RECORD_AUDIO" />` to `androidApp/src/AndroidManifest.xml` and implement `AndroidAudioPermissionChecker` plus Compose `rememberAudioPermissionRequester()` helper in `shared/src@android/livetutor/` (adding `androidx-activity-compose` to `shared/module.yaml` `dependencies@android` if required).
- [x] 3.3 Implement `AndroidAudioController` in `shared/src@android/livetutor/data/` using `AudioRecord` (`MediaRecorder.AudioSource.VOICE_COMMUNICATION`, hardware `AcousticEchoCanceler` and `NoiseSuppressor` when available), `AudioTrack` (`MODE_STREAM`, low-latency voice communication attributes, instant `flushPlayback()`), mute/unmute handling, and permission check before capture; verify with `.\kotlin.bat build`.

## 4. Koin DI Wiring & Final Verification

- [x] 4.1 Create `livetutorModule` in `shared/src/livetutor/di/LiveTutorModule.kt` (registering `ProviderRegistry`), include it in `appModule` (`shared/src/core/di/AppModule.kt`), create `androidLiveTutorModule` in `shared/src@android/livetutor/di/AndroidLiveTutorModule.kt` (binding `AudioController` and `AudioPermissionChecker`), and register `androidLiveTutorModule` in `androidApp/src/MainActivity.kt`.
- [x] 4.2 Run `.\kotlin.bat check`, `.\kotlin.bat test`, and `.\kotlin.bat build` to verify all shared and Android targets compile and all unit/integration tests pass.
