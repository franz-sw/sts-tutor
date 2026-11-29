# Spec Delta

## MODIFIED Requirements

### Requirement: Provider identity and session creation
The Grok Voice provider SHALL expose provider ID `"grok_voice"` and a human-readable display name, expose supported models `grok-voice-3.0` (default) and `grok-voice-latest`, and create configured real-time voice sessions using the supplied `VoiceSessionConfig` (defaulting to model `"grok-voice-3.0"` when no custom model is specified).

#### Scenario: Resolving and creating a Grok voice session
- **WHEN** a caller retrieves the provider with ID `"grok_voice"` from the provider registry and invokes `createSession`
- **THEN** the provider returns a `RealtimeVoiceSession` configured with the supplied API key, model name, system instructions, voice ID, target language, audio format, and tool definitions

#### Scenario: Querying Grok supported models
- **WHEN** a caller queries the supported-models list on the `"grok_voice"` provider
- **THEN** the list contains `grok-voice-3.0` and `grok-voice-latest` with `grok-voice-3.0` as the default
