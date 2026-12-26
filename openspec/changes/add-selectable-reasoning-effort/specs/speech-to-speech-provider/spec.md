# Spec Delta

## MODIFIED Requirements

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
