# grok-voice-provider Specification

## Purpose

Provides the concrete xAI Grok Voice 3.0 Realtime WebSocket implementation of the speech-to-speech provider contract, enabling authenticated full-duplex PCM16 voice sessions, server-side VAD barge-in, and bidirectional tool calling.

## Requirements

### Requirement: Provider identity and session creation
The Grok Voice provider SHALL expose provider ID `"grok_voice"` and display name `"xAI"`, expose supported models `grok-voice-3.0` (default) and `grok-voice-latest`, and create configured real-time voice sessions using the supplied `VoiceSessionConfig` (defaulting to model `"grok-voice-3.0"` when no custom model is specified).

#### Scenario: Resolving and creating a Grok voice session
- **WHEN** a caller retrieves the provider with ID `"grok_voice"` from the provider registry and invokes `createSession`
- **THEN** the provider returns a `RealtimeVoiceSession` configured with the supplied API key, model name, system instructions, voice ID, target language, audio format, and tool definitions

#### Scenario: Querying Grok supported models
- **WHEN** a caller queries the supported-models list on the `"grok_voice"` provider
- **THEN** the list contains `grok-voice-3.0` and `grok-voice-latest` with `grok-voice-3.0` as the default

### Requirement: Authenticated Realtime WebSocket connection and session setup
Upon `connect()`, the session SHALL open a WebSocket connection to `wss://api.x.ai/v1/realtime` with `Authorization: Bearer <apiKey>` and the configured model query parameter, send a `session.update` payload on open, and emit `VoiceSessionEvent.Connected`.

#### Scenario: Successful connection and session configuration
- **WHEN** `connect()` is invoked with a valid API key and configuration
- **THEN** the session connects with bearer authorization, transmits `session.update` containing system instructions, PCM16 input/output audio format matching `AudioFormat`, server-side VAD turn detection, optional voice ID, `audio.input.transcription.language_hint` derived from the configured target language, and registered `tools`, and emits `VoiceSessionEvent.Connected`

#### Scenario: Target language is sent as transcription hint
- **WHEN** `connect()` is invoked with a `VoiceSessionConfig` whose `language` is `es`
- **THEN** the `session.update` payload contains `audio.input.transcription.language_hint` with the BCP-47 expansion `es-ES` (bare `es` is not accepted by xAI and is expanded to a regional variant; explicit variants such as `es-MX` or `pt-BR` are preserved and case-normalized)

#### Scenario: Authentication failure on connect
- **WHEN** the Realtime endpoint rejects the connection with HTTP 401 or 403
- **THEN** the session emits a non-recoverable `VoiceSessionEvent.Error` indicating an authentication/API key failure and transitions to disconnected without crashing

### Requirement: Bidirectional PCM16 audio streaming
While connected, the session SHALL encode outgoing PCM16 microphone chunks into `input_audio_buffer.append` events and decode incoming assistant audio delta payloads into `VoiceSessionEvent.AudioOutputChunk` events, updating assistant speaking state accordingly.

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
- **THEN** the session emits `VoiceSessionEvent.UserSpeechStarted`, sends a response cancellation event if an assistant response is active, and emits `VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false)`

#### Scenario: Explicit caller interruption
- **WHEN** the caller invokes `interrupt()` while connected
- **THEN** the session sends a `response.cancel` event to the server and emits `VoiceSessionEvent.AssistantSpeakingStateChanged(isSpeaking = false)` if the assistant was speaking

### Requirement: Full tool-calling round-trip
The session SHALL parse incoming Grok function call completion events into `VoiceSessionEvent.ToolCallRequested`, and SHALL send tool outputs back via `conversation.item.create` (`function_call_output`) followed by `response.create` when `submitToolResult` is invoked.

#### Scenario: Receiving a function call from Grok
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

### Requirement: Configurable reasoning effort in Grok session setup
The Grok Voice session SHALL map the configured vendor-agnostic reasoning effort onto Grok Voice's binary `reasoning.effort` scale in the `session.update` payload: `None` SHALL be sent as `"none"`, any other explicit effort (`Minimal`, `Low`, `Medium`, `High`, `XHigh`) SHALL be sent as `"high"`, and `Auto` SHALL omit the field entirely so the server default (`"high"`) applies.

#### Scenario: Auto sends no reasoning field
- **WHEN** `connect()` is invoked with `reasoningEffort = Auto`
- **THEN** the `session.update` payload contains no `reasoning` field and the session otherwise connects as today

#### Scenario: Explicit effort above None enables high reasoning
- **WHEN** `connect()` is invoked with `reasoningEffort = Medium` (or `Low`, `Minimal`, `High`, or `XHigh`)
- **THEN** the `session.update` payload contains `reasoning.effort` set to `"high"`

#### Scenario: None disables reasoning
- **WHEN** `connect()` is invoked with `reasoningEffort = None`
- **THEN** the `session.update` payload contains `reasoning.effort` set to `"none"`
