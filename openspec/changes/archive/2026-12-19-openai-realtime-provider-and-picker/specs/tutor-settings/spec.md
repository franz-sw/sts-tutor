# Spec Delta

## MODIFIED Requirements

### Requirement: Reactive SettingsState with computed session readiness
The system SHALL expose a reactive `Flow<SettingsState>` containing the current `AppSettings`, credential presence status for the active `providerId` as well as a per-provider key-presence map for registered providers, and a computed `isReadyForSession` boolean that is `true` only when `targetLanguage`, `userLanguage`, `providerId`, and `modelName` are non-blank and a non-empty API key is stored for the active `providerId`.

#### Scenario: Session readiness is false without an API key
- **WHEN** valid languages, CEFR level, provider, and model are configured but no API key is stored for `providerId`
- **THEN** `SettingsState.isReadyForSession` is `false`

#### Scenario: Session readiness becomes true once all prerequisites are met
- **WHEN** valid languages, `providerId`, and `modelName` are set and a valid API key is saved for the active `providerId`
- **THEN** `SettingsState.isReadyForSession` updates reactively to `true`

#### Scenario: Session readiness drops to false when API key is cleared
- **WHEN** the stored API key for the active `providerId` is cleared
- **THEN** `SettingsState.isReadyForSession` updates reactively to `false`

#### Scenario: Switching providers reflects each provider's own key status
- **WHEN** provider A has a stored API key and provider B does not, and the user switches `providerId` from provider A to provider B
- **THEN** `SettingsState.hasApiKey` and `SettingsState.isReadyForSession` update to `false` while provider A's key remains stored

### Requirement: Compose Multiplatform Settings screen
The system SHALL provide a Compose Multiplatform Settings area wired into the Settings navigation entry. Its root SHALL list Setup, Prompt, and Stats rows. Setup SHALL contain session configuration with tappable list-picker rows for provider and model (opening selection lists for providers with per-provider key status badges and for the selected provider's supported models), plus API key status/entry for the active provider, session-readiness status, and inline validation or confirmation feedback. Prompt SHALL contain the additional system prompt editor and history. Stats SHALL contain per-model usage. Selecting a row SHALL open its dedicated sub-screen.

#### Scenario: Settings root shows section list
- **WHEN** the user navigates to the Settings tab
- **THEN** the root displays Setup, Prompt, and Stats rows instead of one combined settings form

#### Scenario: Settings screen renders current configuration and readiness status
- **WHEN** the user opens Setup from the Settings root
- **THEN** the screen displays the current `targetLanguage`, `userLanguage`, `cefrLevel`, tappable `providerId` and `modelName` rows reflecting the current selection, masked API key status (`"Configured"` or `"Not configured"`) for the active provider, and whether the app is ready for a live session

#### Scenario: Prompt sub-screen renders editor and history
- **WHEN** the user selects Prompt
- **THEN** a dedicated screen displays the additional system prompt field with Save, Reset to default, and Clear actions, plus the prompt history

#### Scenario: Stats sub-screen renders usage
- **WHEN** the user selects Stats
- **THEN** a dedicated screen displays per-model daily, monthly, and total usage

#### Scenario: Selecting a provider from the provider picker list
- **WHEN** the user taps the Provider row to open the provider picker list and selects a provider
- **THEN** the list shows each available provider with its key-configured status badge, updates `providerId`, resets `modelName` to that provider's default if the previous model is unsupported, and closes the picker

#### Scenario: Selecting a model from the model picker list
- **WHEN** the user taps the Model row to open the model picker list and selects a supported model
- **THEN** the list shows all models supported by the active provider, updates `modelName`, and closes the picker

## ADDED Requirements

### Requirement: API key draft isolation across provider switches
Switching the active provider SHALL clear any unsaved API key draft and reset API key visibility to masked so credentials entered for one provider are not carried over to another.

#### Scenario: Switching providers clears unsaved API key draft
- **WHEN** the user types an unsaved API key into the draft field (and optionally toggles visibility) and then switches to a different provider
- **THEN** the API key draft is cleared, visibility is reset to masked, and the API Key card displays `"Configured"` or `"Not configured"` for the newly selected provider
