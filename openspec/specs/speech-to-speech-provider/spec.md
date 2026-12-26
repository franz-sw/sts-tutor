# speech-to-speech-provider Specification

## Purpose

Defines the vendor-agnostic Kotlin Multiplatform contract for real-time speech-to-speech voice sessions, tool calling, provider registry resolution, and deterministic test doubles.

## Requirements

### Requirement: Provider-agnostic voice provider and configuration contract
The system SHALL define a vendor-agnostic `SpeechToSpeechProvider` contract exposing a unique `id`, a human-readable `displayName`, its vendor-agnostic `supportedModels` list with a `defaultModelName`, and a `createSession(config: VoiceSessionConfig): RealtimeVoiceSession` factory, where `VoiceSessionConfig` specifies `modelName`, `apiKey`, `systemInstructions`, `voiceId`, `language`, `audioFormat`, `tools`, and a vendor-agnostic `reasoningEffort` (`Auto`, `None`, `Minimal`, `Low`, `Medium`, `High`, `XHigh`, defaulting to `Auto`).

#### Scenario: Creating a session from a provider configuration
- **WHEN** a caller invokes `createSession` on a `SpeechToSpeechProvider` with a valid `VoiceSessionConfig`
- **THEN** the provider returns a `RealtimeVoiceSession` configured with the supplied model, credentials, instructions, voice, target language, audio format, reasoning effort, and tool definitions

#### Scenario: Audio format specifies PCM parameters
- **WHEN** a `VoiceSessionConfig` specifies an `AudioFormat`
- **THEN** the configuration carries sample rate, channel count, and bit depth / encoding parameters independent of any vendor protocol

#### Scenario: Querying a provider's supported models
- **WHEN** a caller queries `supportedModels` and `defaultModelName` on a `SpeechToSpeechProvider`
- **THEN** the provider returns a non-empty supported-model list with a default model contained in that list, without vendor-specific types

#### Scenario: Default reasoning effort is Auto
- **WHEN** a caller creates a `VoiceSessionConfig` without specifying `reasoningEffort`
- **THEN** the configuration carries `Auto`, meaning no provider-specific reasoning parameter is sent

### Requirement: Real-time voice session lifecycle and reactive event stream
The system SHALL define `RealtimeVoiceSession` with lifecycle operations `connect()`, `disconnect()`, `sendAudioChunk(ByteArray)`, `submitToolResult(ToolCallResult)`, and `interrupt()`, and expose a reactive `events: Flow<VoiceSessionEvent>` stream.

#### Scenario: Connecting and disconnecting a session
- **WHEN** `connect()` is called on an idle `RealtimeVoiceSession` and later `disconnect()` is called
- **THEN** the session emits `VoiceSessionEvent.Connected` upon connection and `VoiceSessionEvent.Disconnected` upon disconnection

#### Scenario: Streaming audio and receiving assistant output
- **WHEN** the caller sends PCM bytes via `sendAudioChunk` while connected
- **THEN** the session forwards audio to the backing transport and emits `VoiceSessionEvent.AudioOutputChunk` events as assistant audio arrives

#### Scenario: Speech activity and barge-in interruption
- **WHEN** the user begins speaking or the caller invokes `interrupt()` while the assistant is speaking
- **THEN** the session emits `VoiceSessionEvent.UserSpeechStarted` or updates `VoiceSessionEvent.AssistantSpeakingStateChanged`, and stops/cancels active assistant output generation

#### Scenario: Session error reporting
- **WHEN** a connection, protocol, or transport failure occurs during a session
- **THEN** the session emits `VoiceSessionEvent.Error` with a descriptive error message and recoverable/fatal classification without crashing the caller

### Requirement: Vendor-agnostic tool calling contract
The system SHALL model `ToolDefinition` with `name`, `description`, and JSON Schema `parameters`, `ToolCallRequest` with `callId`, `name`, and `argumentsJson`, and `ToolCallResult` with `callId`, `outputJson`, and `isError`.

#### Scenario: Model invokes a registered tool
- **WHEN** the speech-to-speech session receives a tool invocation from the model
- **THEN** it emits `VoiceSessionEvent.ToolCallRequested` containing the `ToolCallRequest`

#### Scenario: Caller submits tool execution result
- **WHEN** the caller invokes `submitToolResult(ToolCallResult)` with the matching `callId`
- **THEN** the session delivers the tool output back to the model so the conversation can continue

### Requirement: Provider registry resolution
The system SHALL provide a `ProviderRegistry` that registers available `SpeechToSpeechProvider` implementations and resolves a provider by `providerId` without coupling domain or presentation layers to concrete vendor implementations.

#### Scenario: Resolving a registered provider by ID
- **WHEN** a caller queries `ProviderRegistry` with an existing `providerId`
- **THEN** the registry returns the matching `SpeechToSpeechProvider` instance

#### Scenario: Querying an unknown provider ID
- **WHEN** a caller queries `ProviderRegistry` with an unregistered `providerId`
- **THEN** the registry returns `null` (or a typed missing-provider failure on required lookup) and lists available providers via `availableProviders()`

### Requirement: Deterministic fake provider for testing
The system SHALL include a fake `SpeechToSpeechProvider` and `RealtimeVoiceSession` implementation capable of simulating connection, user/assistant speech events, audio output chunks, tool call requests, tool result submission, interruption, and errors deterministically in unit and integration tests.

#### Scenario: Simulating a tool-calling flow in tests
- **WHEN** a test triggers a simulated `ToolCallRequested` event on the fake session and calls `submitToolResult`
- **THEN** the fake session records the submitted `ToolCallResult` and allows the test to assert lifecycle calls and emitted `VoiceSessionEvent`s

### Requirement: Vendor-agnostic transcript events on voice sessions
`VoiceSessionEvent` SHALL include a vendor-agnostic transcript event carrying the speaker role (`User` or `Assistant`) and the transcribed text so `RealtimeVoiceSession` implementations emit completed user and assistant utterances without exposing provider-specific payload schemas.

#### Scenario: User speech transcript is emitted
- **WHEN** the underlying realtime provider completes transcription of a user utterance
- **THEN** the `RealtimeVoiceSession` emits a transcript event with role `User` and the transcribed text

#### Scenario: Assistant speech transcript is emitted
- **WHEN** the underlying realtime provider completes the transcript of an assistant response
- **THEN** the `RealtimeVoiceSession` emits a transcript event with role `Assistant` and the transcribed text

### Requirement: Vendor-agnostic usage reporting events on voice sessions
`VoiceSessionEvent` SHALL include a vendor-agnostic usage event carrying reported text/audio input and output token counts and optional provider-reported USD cost so `RealtimeVoiceSession` implementations surface turn-level usage from `response.done` or equivalent server events without exposing vendor payload schemas.

#### Scenario: Realtime response completion emits usage metrics
- **WHEN** the underlying realtime provider emits a completed response containing token usage metadata
- **THEN** `RealtimeVoiceSession` emits a usage event with the reported input, output, and audio token counts (and optional USD cost)

#### Scenario: Provider response without usage metadata does not emit invalid usage
- **WHEN** the underlying realtime provider completes a response without a `usage` object
- **THEN** the session continues normally without emitting a zero or fabricated usage event
