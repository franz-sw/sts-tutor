# Spec Delta

## ADDED Requirements

### Requirement: Summarization model configuration per provider
`AppSettings` SHALL include `summarizationModelName` (defaulting to the active provider's default summarization text model) and persist it locally across restarts. **Settings -> Setup** SHALL provide a tappable **Summarization Model** picker listing the active provider's supported text models. Switching providers SHALL reset `summarizationModelName` to the new provider's default when the current value is not supported.

#### Scenario: User selects a summarization model in Setup
- **WHEN** the user opens the Summarization Model picker in Settings -> Setup and selects `grok-4.7`
- **THEN** `summarizationModelName` updates to `grok-4.7` and persists across application restarts

#### Scenario: Switching providers resets unsupported summarization model
- **WHEN** the user switches `providerId` from Grok (`grok-4.7`) to OpenAI
- **THEN** `summarizationModelName` resets to OpenAI's default summarization model

### Requirement: Additional system prompt toggle persistence
`AppSettings` SHALL include `useAdditionalSystemPrompt` defaulting to `true` and persist changes locally across application restarts.

#### Scenario: Toggling additional system prompt preference persists
- **WHEN** `useAdditionalSystemPrompt` is set to `false` and the application restarts
- **THEN** `AppSettings` emits `useAdditionalSystemPrompt` as `false`
