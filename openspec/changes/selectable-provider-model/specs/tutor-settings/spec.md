# Spec Delta

## MODIFIED Requirements

### Requirement: CEFR level, provider, and model configuration
The system SHALL allow users to select any CEFR level from `A1` through `C2`, select a speech-to-speech `providerId` from the available provider list, and select a `modelName` from the selected provider's supported model list, without free-text entry for provider or model.

#### Scenario: User updates CEFR level and selects a model
- **WHEN** the user changes `cefrLevel` to `B2` and selects a supported `modelName` for the active provider
- **THEN** the updated `cefrLevel` and `modelName` are persisted and emitted to observers

#### Scenario: Selecting a provider refreshes the model list
- **WHEN** the user selects a different `providerId`
- **THEN** the system offers only that provider's supported models, and resets `modelName` to that provider's default when the current model is not supported

#### Scenario: Provider and model cannot be entered as free text
- **WHEN** the user attempts to persist a blank or unsupported `providerId` or `modelName`
- **THEN** the system does not persist the invalid value and retains the previous valid selection

### Requirement: Compose Multiplatform Settings screen
The system SHALL provide a Compose Multiplatform Settings screen wired into the Settings navigation entry, displaying selectable controls for target language, user language, CEFR level, provider, and model (options for the selected provider), plus API key status/entry, session-readiness status, and inline validation or confirmation feedback.

#### Scenario: Settings screen renders current configuration and readiness status
- **WHEN** the user navigates to the Settings tab
- **THEN** the screen displays the current `targetLanguage`, `userLanguage`, `cefrLevel`, `providerId`, `modelName` with provider/model selectors reflecting the selection, masked API key status, and whether the app is ready for a live session
