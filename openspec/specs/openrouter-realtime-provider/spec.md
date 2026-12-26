# openrouter-realtime-provider Specification

## Purpose

Implements an OpenRouter-backed speech-to-speech provider over OpenRouter's Realtime WebSocket API for Live Tutor and routes Live Summarization and Chat Agent text completions through OpenRouter when selected.

## Requirements

### Requirement: OpenRouter speech-to-speech provider registration and initial models
The system SHALL register a `SpeechToSpeechProvider` with `id = "openrouter"` and `displayName = "OpenRouter"`, exposing `openai/gpt-realtime-2.1`, `openai/gpt-realtime-2.1-mini`, and `x-ai/grok-voice` as its initial supported voice models (defaulting to `openai/gpt-realtime-2.1`).

#### Scenario: Provider registry resolves OpenRouter for Live Tutor
- **WHEN** `ProviderRegistry` is queried for `providerId = "openrouter"`
- **THEN** it returns the OpenRouter `SpeechToSpeechProvider` with `openai/gpt-realtime-2.1`, `openai/gpt-realtime-2.1-mini`, and `x-ai/grok-voice` in `supportedModels`

### Requirement: OpenRouter Realtime WebSocket session lifecycle and protocol adaptation
The OpenRouter `RealtimeVoiceSession` SHALL connect to `wss://openrouter.ai/api/alpha/realtime?model=<modelName>` with Bearer authentication, stream PCM audio, handle function tool calls and transcripts, and adapt GA vs. model-specific `session.update` fields (such as `audio.input.transcription` on `x-ai/grok-voice` vs `openai/gpt-realtime-2.1`).

#### Scenario: Connecting and streaming a live session via OpenRouter
- **WHEN** a Live Tutor session starts with `providerId = "openrouter"`, a valid OpenRouter API key, and `modelName = "openai/gpt-realtime-2.1"`
- **THEN** the session opens `wss://openrouter.ai/api/alpha/realtime?model=openai/gpt-realtime-2.1` with Bearer auth, configures `session.update`, and emits `Connected`, audio, transcript, tool call, and usage events

#### Scenario: Using x-ai/grok-voice through OpenRouter applies compatible transcription config
- **WHEN** a Live Tutor session connects via OpenRouter with `modelName = "x-ai/grok-voice"`
- **THEN** the `session.update` payload configures `audio.input.transcription = {}` without an unsupported transcription `model` field

### Requirement: OpenRouter chat completions routing for Live Summarization and Chat Agent
When `openrouter` is selected as the provider for Live Summarization or Chat Agent, the system SHALL send chat completion requests to `https://openrouter.ai/api/v1/chat/completions` using the stored OpenRouter API key and parse response content and `usage` metadata.

#### Scenario: Live Summarization routes to OpenRouter when active Live provider is openrouter
- **WHEN** the active Live Tutor `providerId` is `openrouter` and the user triggers session summarization
- **THEN** the summarizer calls `https://openrouter.ai/api/v1/chat/completions` with the configured `summarizationModelName` and OpenRouter API key

#### Scenario: Chat Agent routes to OpenRouter when chatAgentProviderId is openrouter
- **WHEN** `chatAgentProviderId` is `openrouter` and the user sends a Chat turn
- **THEN** the Chat Agent calls `https://openrouter.ai/api/v1/chat/completions` with `chatAgentModelName` and the OpenRouter API key

### Requirement: Configurable reasoning effort in OpenRouter Realtime session setup
The OpenRouter Realtime session SHALL map the configured vendor-agnostic reasoning effort onto `session.reasoning.effort` in the `session.update` payload using OpenRouter realtime's scale: `Low` SHALL be sent as `"low"`, `Medium` as `"medium"`, and `High`/`XHigh` as `"high"`; `Minimal` and `None` SHALL be clamped to `"low"` or omitted (OpenRouter realtime rejects `"minimal"`); and `Auto` SHALL omit the field entirely so the server default applies. Values outside the OpenRouter realtime scale SHALL never be sent verbatim.

#### Scenario: Auto sends no reasoning field
- **WHEN** a Live Tutor session connects via OpenRouter with `reasoningEffort = Auto`
- **THEN** the `session.update` payload contains no `reasoning` field and the session otherwise connects as today

#### Scenario: Explicit effort is sent on the OpenRouter scale
- **WHEN** a Live Tutor session connects via OpenRouter with `reasoningEffort = XHigh`
- **THEN** the `session.update` payload contains `reasoning.effort` set to `"high"`

#### Scenario: Off-scale efforts are never sent verbatim
- **WHEN** a Live Tutor session connects via OpenRouter with `reasoningEffort = Minimal` or `None`
- **THEN** the `session.update` payload does not contain `"minimal"` or `"none"` as the effort value
