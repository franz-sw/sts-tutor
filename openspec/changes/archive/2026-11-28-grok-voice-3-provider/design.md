# Design

## Context

See `proposal.md` for motivation and scope. Currently:
- `shared/src/livetutor/domain/` defines `SpeechToSpeechProvider`, `RealtimeVoiceSession`, `VoiceSessionConfig`, `VoiceSessionEvent`, `ToolDefinition`, `ToolCallRequest`, `ToolCallResult`, `AudioFormat` (`24_000 Hz`, mono, `PCM_16BIT`), and `ProviderRegistry`.
- `shared/src/settings/domain/AppSettings.kt` already defaults `providerId = "grok_voice"` and `modelName = "grok-voice-3.0"`.
- `libs.versions.toml` has `ktor = "3.1.2"` with `ktor-client-core`, but does not yet include `ktor-client-websockets`, an Android WebSocket engine, or `ktor-client-mock`.
- `shared/src/livetutor/di/LiveTutorModule.kt` wires `ProviderRegistry` via `getAll<SpeechToSpeechProvider>()`, and `shared/src@android/livetutor/di/AndroidLiveTutorModule.kt` provides Android-specific bindings.

## Goals / Non-Goals

**Goals:**
- Implement `GrokVoiceProvider` (`id = "grok_voice"`) and `GrokRealtimeSession` in `shared/src/livetutor/data/` using Ktor WebSockets and `kotlinx.serialization`.
- Support full-duplex PCM16 audio streaming, `session.update` initialization, server VAD barge-in, full tool-calling round-trip (`ToolCallRequested` -> `submitToolResult` -> `response.create`), and clean error/lifecycle handling.
- Keep `GrokRealtimeSession` cleanly unit-testable with mocked WebSocket frames and deterministic coroutines.

**Non-Goals:**
- Modifying `livetutor/domain/` contracts or `livetutor/presentation/` UI.
- Implementing `LiveTutorViewModel` or wiring `AudioController` to `RealtimeVoiceSession` (separate change).
- Adding iOS Ktor engine bindings beyond keeping `shared/src/` KMP-compatible.

## Decisions

### 1. Layer placement and Ktor WebSocket DI
- **Decision**: Place `GrokVoiceProvider`, `GrokRealtimeSession`, and Grok protocol models in `shared/src/livetutor/data/`. Add `ktor-client-websockets` to `shared/module.yaml` common dependencies, `ktor-client-okhttp` to `dependencies@android` (in `shared/module.yaml`), and `ktor-client-mock` to `test-dependencies`. Provide the Android `HttpClientEngine` (OkHttp) from `androidLiveTutorModule` and construct the `HttpClient` (with `WebSockets` installed) + `GrokVoiceProvider` in `livetutorModule`.
- **Rationale**: Keeps `shared/src/` platform-agnostic and testable while giving Android a battle-tested WebSocket engine (`OkHttp`) that surfaces HTTP 401/403 handshake errors cleanly.
- **Alternatives considered**: Using `ktor-client-cio` everywhere (CIO can have TLS/ALPN quirks on older Android devices compared to OkHttp) or instantiating `HttpClient` directly inside `GrokVoiceProvider` (harder to inject `MockEngine` in tests).

### 2. Testable WebSocket transport seam
- **Decision**: Introduce a small internal `GrokRealtimeSocket` (or `GrokWebSocketTransport`) interface in `livetutor/data/` with a Ktor `DefaultClientWebSocketSession` implementation (`KtorGrokRealtimeSocket`). `GrokVoiceProvider` accepts a `GrokSocketFactory` (defaulting to Ktor `HttpClient.webSocketSession`) so tests can supply a deterministic in-memory fake socket emitting/capturing JSON frames, alongside Ktor `MockEngine` tests for HTTP handshake/header verification.
- **Rationale**: Ktor's `MockEngine` has limited ergonomics for bidirectional WebSocket frame streaming in multi-step barge-in and tool-call tests; a thin internal socket interface keeps `GrokRealtimeSession` 100% deterministic in `runTest`.

### 3. xAI Grok Voice 3.0 Realtime Protocol Mapping
- **Decision**: Model Grok client and server JSON messages with `@Serializable` DTOs using `Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }`.
  - **Connect**: `wss://api.x.ai/v1/realtime?model=<modelName>` (falling back to `"grok-voice-3.0"` if blank) with header `Authorization: Bearer <apiKey>`.
  - **Session config (`session.update`)**: Sent immediately on socket open with `instructions`, optional `voice`, `input_audio_format = "pcm16"`, `output_audio_format = "pcm16"` (plus audio sample rate metadata if needed), `turn_detection = ServerVad(type = "server_vad")`, and `tools` mapped from `ToolDefinition` (`type = "function"`, `name`, `description`, `parameters`).
  - **Outgoing audio**: Encode `ByteArray` using `kotlin.io.encoding.Base64.encode(...)` into `input_audio_buffer.append`.
  - **Incoming audio**: Decode `response.output_audio.delta` (and accept `response.audio.delta` alias) base64 `delta` into `VoiceSessionEvent.AudioOutputChunk`. Emit `AssistantSpeakingStateChanged(true)` on first delta of a response and `AssistantSpeakingStateChanged(false)` on `response.output_audio.done` / `response.audio.done` / `response.done`.
  - **Barge-in / VAD**: On `input_audio_buffer.speech_started`, emit `UserSpeechStarted`; if assistant is currently speaking, emit `AssistantSpeakingStateChanged(false)` and send `response.cancel` so server output stops promptly. On `input_audio_buffer.speech_stopped`, emit `UserSpeechStopped`. On `interrupt()`, send `response.cancel` and clear assistant speaking state.
  - **Tool calling**: On `response.function_call_arguments.done`, emit `VoiceSessionEvent.ToolCallRequested(ToolCallRequest(callId, name, arguments))`. On `submitToolResult(result)`, send `conversation.item.create` (`type = "function_call_output"`, `call_id`, `output`) followed by `response.create`.
- **Rationale**: Aligns with xAI's Realtime API and isolates any future schema adjustments inside `livetutor/data/`.

### 4. Concurrency, Thread Safety, and Shutdown
- **Decision**: Each `GrokRealtimeSession` manages a `SupervisorJob` child scope for its WebSocket reader loop and serializes outgoing frames through a `Mutex` (or bounded `Channel`) so `sendAudioChunk`, `submitToolResult`, and `interrupt` never interleave or race on `send()`. `disconnect()` is idempotent, cancels the reader job, closes the WebSocket gracefully, and emits `VoiceSessionEvent.Disconnected` once.
- **Rationale**: Prevents coroutine leaks, `ClosedSendChannelException` crashes during teardown, and concurrent frame corruption.

## Risks / Trade-offs

- **[xAI Realtime event naming variations]** → Mitigation: Configure `Json { ignoreUnknownKeys = true }` and handle both `response.output_audio.*` and `response.audio.*` event type strings in the incoming dispatcher.
- **[HTTP 401/403 handshake exception differences across engines]** → Mitigation: Inspect `ResponseException` / `ClientRequestException` status codes as well as exception messages for `401`/`403` to reliably classify auth failures as `VoiceSessionEvent.Error(isRecoverable = false)`.
- **[High-frequency mic audio chunks backpressuring socket]** → Mitigation: Use a `MutableSharedFlow` with `extraBufferCapacity = 64` and `DROP_OLDEST` for `events`, and guard `sendAudioChunk` when disconnected so stale chunks are dropped rather than throwing.
