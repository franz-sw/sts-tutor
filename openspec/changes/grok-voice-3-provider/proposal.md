# Proposal

## Why

The `livetutor` feature already defines a vendor-agnostic `SpeechToSpeechProvider` and `RealtimeVoiceSession` contract alongside Android full-duplex PCM16 audio capture/playback, but there is no concrete provider implementation yet to connect to a live AI voice backend. Implementing the xAI Grok Voice 3.0 Realtime WebSocket provider (`grok_voice` / `grok-voice-3.0`) enables real-time, voice-first language tutoring sessions with tool calling and barge-in interruption while keeping `domain` and `presentation` completely decoupled from vendor protocols.

## What Changes

- Add `GrokVoiceProvider` and `GrokRealtimeSession` in `shared/src/livetutor/data/` implementing `SpeechToSpeechProvider` and `RealtimeVoiceSession` using Ktor WebSockets and `kotlinx.serialization`.
- Connect to xAI's Realtime WebSocket endpoint (`wss://api.x.ai/v1/realtime`) using `Authorization: Bearer <apiKey>` and the configured model name from `VoiceSessionConfig` (defaulting to `grok-voice-3.0`).
- Send a `session.update` configuration payload on connection open containing dynamic system instructions, PCM16 audio input/output format matching `AudioFormat` (`24_000 Hz`, mono, 16-bit), server-side VAD / turn detection, optional voice selection, and registered `ToolDefinition` schemas.
- Implement bidirectional audio streaming: base64-encode outgoing mic PCM16 chunks into `input_audio_buffer.append` events, decode incoming audio delta events into `VoiceSessionEvent.AudioOutputChunk`, and handle `input_audio_buffer.speech_started` / `speech_stopped` / `interrupt()` for clean barge-in and playback cancellation.
- Implement the full tool-calling round-trip: parse Grok function call events into `VoiceSessionEvent.ToolCallRequested` and handle `submitToolResult` by sending `conversation.item.create` (`function_call_output`) followed by `response.create`.
- Handle connection/HTTP errors (including 401/403 invalid API key), network drops, and graceful `disconnect()` shutdown without leaking coroutines or WebSocket sessions.
- Wire `GrokVoiceProvider` into Koin (`livetutorModule` / `androidLiveTutorModule` for the Ktor WebSocket client engine) so `ProviderRegistry` resolves `grok_voice`.
- Add Ktor WebSocket, Android engine (`ktor-client-okhttp` or `ktor-client-cio`), and `ktor-client-mock` dependencies to `libs.versions.toml` and `shared/module.yaml`.
- Add unit tests verifying JSON protocol serialization/deserialization, session initialization, audio streaming, barge-in, error handling, and tool-call round-trip using mocked WebSocket frames.

## Capabilities

### New Capabilities
- `grok-voice-provider`: Concrete xAI Grok Voice 3.0 Realtime WebSocket implementation of `SpeechToSpeechProvider` and `RealtimeVoiceSession`, covering authentication, `session.update` setup, bidirectional PCM16 streaming, server VAD barge-in, tool-call round-trip, and lifecycle/error handling.

### Modified Capabilities
<!-- None: the existing `SpeechToSpeechProvider` and `RealtimeVoiceSession` contracts already support all required configuration, events, and tool-call primitives. -->

## Impact

- **Code (`shared/src/livetutor/data/` & `di/`)**: New `GrokVoiceProvider`, `GrokRealtimeSession`, Grok Realtime protocol DTOs, and Koin bindings in `livetutorModule` / `androidLiveTutorModule`.
- **Dependencies (`libs.versions.toml`, `shared/module.yaml`)**: Add `ktor-client-websockets`, an Android-capable Ktor WebSocket engine (`ktor-client-okhttp` or `ktor-client-cio`), and `ktor-client-mock` for tests.
- **Tests (`shared/test/livetutor/data/`)**: Unit tests for Grok JSON serialization/deserialization, session lifecycle, error mapping, barge-in, and tool-call round-trip.
- **Boundary preservation**: `livetutor/domain/` and `livetutor/presentation/` remain untouched and completely free of xAI/Grok types.
