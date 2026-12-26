# openai-realtime-provider Specification

## Purpose

Provides the concrete OpenAI Realtime WebSocket implementation of the speech-to-speech provider contract, enabling authenticated full-duplex PCM16 voice sessions, server-side VAD barge-in, and bidirectional tool calling with `gpt-realtime-2.1` and `gpt-realtime-2.1-mini`.

## Requirements

### Requirement: Provider identity and session creation
The OpenAI Realtime provider SHALL expose provider ID `"openai_realtime"` and display name `"OpenAI"`, expose supported models `gpt-realtime-2.1` (default) and `gpt-realtime-2.1-mini`, and create configured real-time voice sessions using the supplied `VoiceSessionConfig` (defaulting to `"gpt-realtime-2.1"` when `modelName` is blank).

#### Scenario: Resolving and creating an OpenAI Realtime voice session
- **WHEN** a caller retrieves the provider with ID `"openai_realtime"` from the provider registry and invokes `createSession`
- **THEN** the provider returns a `RealtimeVoiceSession` configured with the supplied API key, model name, system instructions, voice ID, target language, audio format, and tool definitions

#### Scenario: Querying OpenAI supported models
- **WHEN** a caller queries the supported-models list on the `"openai_realtime"` provider
- **THEN** the list contains `gpt-realtime-2.1` and `gpt-realtime-2.1-mini` with `gpt-realtime-2.1` as the default

### Requirement: Authenticated Realtime WebSocket connection and session setup
Upon `connect()`, the session SHALL open a WebSocket connection to `wss://api.openai.com/v1/realtime` with the `model` query parameter and `Authorization: Bearer <apiKey>` header, send a GA `session.update` payload on open, and emit `VoiceSessionEvent.Connected`.

#### Scenario: Successful connection and session configuration
- **WHEN** `connect()` is invoked with a valid API key and configuration
- **THEN** the session connects with bearer authorization, transmits `session.update` containing system instructions, PCM16 input/output audio format matching `AudioFormat`, server-side VAD turn detection, optional voice ID, and registered `tools`, and emits `VoiceSessionEvent.Connected`

#### Scenario: Authentication failure on connect
- **WHEN** the OpenAI Realtime endpoint rejects the connection with HTTP 401 or 403
- **THEN** the session emits a non-recoverable `VoiceSessionEvent.Error` indicating an authentication/API key failure and transitions to disconnected without crashing

### Requirement: Bidirectional PCM16 audio streaming
While connected, the session SHALL encode outgoing PCM16 microphone chunks into `input_audio_buffer.append` events and decode incoming assistant audio delta payloads (`response.output_audio.delta`) into `VoiceSessionEvent.AudioOutputChunk` events, updating assistant speaking state accordingly.

#### Scenario: Sending microphone PCM16 chunks
- **WHEN** the caller invokes `sendAudioChunk(pcmBytes)` on a connected session
- **THEN** the session base64-encodes the PCM16 bytes and transmits an `input_audio_buffer.append` JSON event over the WebSocket

#### Scenario: Receiving assistant audio deltas
- **WHEN** the server sends an assistant audio delta event containing base64-encoded PCM16 audio
- **THEN** the session emits `VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = true)` if not already speaking, followed by `VoiceSessionEvent.AudioOutputChunk` with the decoded PCM bytes

#### Scenario: Assistant audio stream finishes
- **WHEN** the server signals that the assistant audio response is complete
- **THEN** the session emits `VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false)`

### Requirement: Server-side VAD and barge-in interruption
The session SHALL emit `VoiceSessionEvent.UserSpeechStarted` and `VoiceSessionEvent.UserSpeechStopped` on server VAD events, and SHALL cancel active assistant audio output when user speech starts or when `interrupt()` is invoked.

#### Scenario: User barge-in during assistant speech
- **WHEN** the server sends `input_audio_buffer.speech_started` while the assistant is speaking
- **THEN** the session emits `VoiceSessionEvent.UserSpeechStarted`, sends a `response.cancel` event if an assistant response is active, and emits `VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false)`

#### Scenario: Explicit caller interruption
- **WHEN** the caller invokes `interrupt()` while connected
- **THEN** the session sends a `response.cancel` event to the server and emits `VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false)` if the assistant was speaking

### Requirement: Full tool-calling round-trip
The session SHALL parse incoming OpenAI function call completion events into `VoiceSessionEvent.ToolCallRequested`, and SHALL send tool outputs back via `conversation.item.create` (`function_call_output`) followed by `response.create` when `submitToolResult` is invoked.

#### Scenario: Receiving a function call from OpenAI
- **WHEN** the server sends a completed function call item event with `call_id`, `name`, and `arguments`
- **THEN** the session emits `VoiceSessionEvent.ToolCallRequested` with the matching `ToolCallRequest`

#### Scenario: Submitting a tool result and continuing response
- **WHEN** the caller invokes `submitToolResult(result)` with `callId` and `outputJson`
- **THEN** the session sends a `conversation.item.create` event with type `"function_call_output"`, `call_id`, and `output`, followed by a `response.create` event so the model continues speaking

### Requirement: Connection error handling and graceful shutdown
The session SHALL report network drops, protocol errors, and malformed payloads via `VoiceSessionEvent.Error`, and SHALL close the WebSocket and cancel internal coroutines cleanly on `disconnect()`.

#### Scenario: Unexpected network drop during active session
- **WHEN** the underlying WebSocket closes unexpectedly or fails with a network exception
- **THEN** the session emits `VoiceSessionEvent.Error` (with `isRecoverable = true` for transient drops) and `VoiceSessionEvent.Disconnected`, cleaning up its internal reader/sender coroutines

#### Scenario: Graceful disconnect
- **WHEN** the caller invokes `disconnect()`
- **THEN** the session closes the WebSocket cleanly, cancels its internal coroutine scope without leaking jobs, and emits `VoiceSessionEvent.Disconnected`

### Requirement: Configurable reasoning effort in OpenAI Realtime session setup
The OpenAI Realtime session SHALL map the configured vendor-agnostic reasoning effort onto `session.reasoning.effort` in the `session.update` payload: `Minimal`, `Low`, `Medium`, `High`, and `XHigh` SHALL be sent as the matching lowercase values; `None` SHALL be omitted because OpenAI Realtime reasoning models do not accept a reasoning-off value; and `Auto` SHALL omit the field entirely so the server default (`"low"`) applies.

#### Scenario: Auto sends no reasoning field
- **WHEN** `connect()` is invoked with `reasoningEffort = Auto`
- **THEN** the `session.update` payload contains no `reasoning` field and the session otherwise connects as today

#### Scenario: Explicit effort is sent to the session
- **WHEN** `connect()` is invoked with `reasoningEffort = High`
- **THEN** the `session.update` payload contains `reasoning.effort` set to `"high"`

#### Scenario: None is omitted instead of sent
- **WHEN** `connect()` is invoked with `reasoningEffort = None`
- **THEN** the `session.update` payload contains no `reasoning` field, so the session follows the server default rather than being rejected
