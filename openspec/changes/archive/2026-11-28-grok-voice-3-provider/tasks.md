# Tasks

## 1. Dependencies & Ktor WebSocket Setup

- [x] 1.1 Add `ktor-client-websockets`, `ktor-client-okhttp`, and `ktor-client-mock` to `libs.versions.toml` and `shared/module.yaml` (`ktor-client-websockets` in common `dependencies`, `ktor-client-okhttp` in `dependencies@android`, `ktor-client-mock` in `test-dependencies`), and verify `.\kotlin.bat build` succeeds.

## 2. Grok Realtime Protocol DTOs & Serialization

- [x] 2.1 Create Grok Realtime protocol models in `shared/src/livetutor/data/GrokRealtimeProtocol.kt` (`session.update`, `input_audio_buffer.append`, `conversation.item.create`, `response.create`, `response.cancel`, and server event payloads for audio deltas, speech started/stopped, function call completion, and errors).
- [x] 2.2 Add unit tests in `shared/test/livetutor/data/GrokRealtimeProtocolTest.kt` verifying JSON serialization of `session.update` (instructions, PCM16 format, server VAD, tools), `input_audio_buffer.append`, `function_call_output` + `response.create`, and deserialization of Grok server events; verify with `.\kotlin.bat test`.

## 3. GrokVoiceProvider & GrokRealtimeSession Implementation

- [x] 3.1 Implement internal `GrokRealtimeSocket` / `KtorGrokRealtimeSocket` WebSocket transport in `shared/src/livetutor/data/GrokRealtimeSocket.kt` connecting to `wss://api.x.ai/v1/realtime?model=<model>` with `Authorization: Bearer <apiKey>`.
- [x] 3.2 Implement `GrokVoiceProvider` (`id = "grok_voice"`, `displayName = "xAI Grok Voice 3.0"`, defaulting blank model to `"grok-voice-3.0"`) and `GrokRealtimeSession` in `shared/src/livetutor/data/GrokVoiceProvider.kt` and `GrokRealtimeSession.kt`, handling `session.update` on open, bidirectional PCM16 base64 streaming, VAD barge-in & `interrupt()`, tool-calling round-trip (`ToolCallRequested` -> `submitToolResult` -> `response.create`), 401/403 & network error mapping, and coroutine/socket cleanup on `disconnect()`.
- [x] 3.3 Add unit tests in `shared/test/livetutor/data/GrokRealtimeSessionTest.kt` using mocked WebSocket frames to verify `session.update` on connect, outgoing/incoming audio chunks, barge-in interruption, tool-call round-trip, 401/403 auth error handling, network drop recovery, and graceful `disconnect()` without coroutine leaks; verify with `.\kotlin.bat test`.

## 4. Koin DI Wiring & Final Verification

- [x] 4.1 Wire `HttpClientEngine` (OkHttp) in `shared/src@android/livetutor/di/AndroidLiveTutorModule.kt` and `HttpClient` (with `WebSockets`) + `GrokVoiceProvider` (`bind SpeechToSpeechProvider::class`) in `shared/src/livetutor/di/LiveTutorModule.kt`, and verify `ProviderRegistry` resolves `"grok_voice"`.
- [x] 4.2 Run `.\kotlin.bat check` and `.\kotlin.bat test` across the workspace to confirm all compilation, lint/check, and test suites pass with no domain/presentation boundary leaks.
