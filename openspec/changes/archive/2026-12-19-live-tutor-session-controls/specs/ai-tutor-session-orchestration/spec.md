# Spec Delta

## MODIFIED Requirements

### Requirement: Session startup validates readiness and loads session context
When starting a tutoring session, the system SHALL read the active settings, verify a non-empty API key exists for the selected provider, resolve the provider, build system instructions, and connect audio and the voice session. When `includeVocabularyInSession` is enabled, startup SHALL also fetch active targeting and due maintenance vocabulary for the target language and register the vocabulary tools; when disabled, startup SHALL skip the vocabulary fetch and register only non-vocabulary tools.

#### Scenario: Successful session startup when ready
- **WHEN** a session start is requested while target language, user language, provider, model name, and a non-empty API key are configured
- **THEN** the system transitions connection state through connecting to connected, starts audio capture/playback, and opens a voice session with the generated system instructions, the target language, and tool definitions

#### Scenario: Startup fails when API key is missing
- **WHEN** a session start is requested and no API key is stored for the active provider
- **THEN** the system does not connect to the provider or start audio, and surfaces an error state indicating missing credentials

#### Scenario: Startup fails when provider is unavailable
- **WHEN** a session start is requested for a provider identifier that is not registered
- **THEN** the system does not start audio and surfaces an error state indicating the provider could not be resolved

#### Scenario: Session startup with vocabulary inclusion disabled
- **WHEN** a session starts while `includeVocabularyInSession` is disabled
- **THEN** the system does not fetch session vocabulary, registers only non-vocabulary tools, and connects with instructions that contain no vocabulary-saving or reinforcement guidance