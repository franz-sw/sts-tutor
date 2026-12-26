# Spec Delta

## MODIFIED Requirements

### Requirement: Tutor settings data model and defaults
The system SHALL define a platform-agnostic `AppSettings` model containing `targetLanguage`, `userLanguage`, `cefrLevel` (`A1`, `A2`, `B1`, `B2`, `C1`, `C2`), `providerId`, `modelName`, `includeVocabularyInSession`, and per-role reasoning-effort settings for Live Tutor STS voice, Live Tutor summarization, and Chat agent (each with values `Auto`, `None`, `Minimal`, `Low`, `Medium`, `High`, `XHigh`), with defaults of `B1` for `cefrLevel`, `grok_voice` for `providerId`, `grok-voice-3.0` for `modelName`, `true` for `includeVocabularyInSession`, and `Auto` for all three reasoning-effort settings.

#### Scenario: Initial settings use safe defaults
- **WHEN** the application starts with no previously saved preferences
- **THEN** the active settings report `cefrLevel` as `B1`, `providerId` as `grok_voice`, `modelName` as `grok-voice-3.0`, and `includeVocabularyInSession` as `true`

#### Scenario: Reasoning-effort settings default to Auto
- **WHEN** the application starts with no previously saved reasoning-effort preferences (including after upgrading from a version without these settings)
- **THEN** all three per-role reasoning-effort settings report `Auto`

### Requirement: Compose Multiplatform Settings screen
The Settings root SHALL list Setup, Prompt, and Stats rows. Setup SHALL include shared language/CEFR controls, Live Tutor controls, independent Chat controls, and separate Live/Chat readiness banners, with all model pickers supporting cost display, provider search, and custom models. The Live Tutor voice model row SHALL be labeled "STS Model". Setup SHALL additionally provide one reasoning-effort picker row directly below each of the STS Model, Summarization Model, and Chat Agent Model rows, styled like the other picker rows; when the selected model for a role supports no reasoning effort, that row SHALL be disabled and display "Unsupported" instead of a selectable value. Prompt SHALL provide separate Live and Chat editors and histories. Stats SHALL show Live, Chat, and Total usage cards.

#### Scenario: Settings root shows section list
- **WHEN** the user navigates to the Settings tab
- **THEN** the root displays Setup, Prompt, and Stats rows instead of one combined settings form

#### Scenario: Settings screen renders current configuration and readiness status
- **WHEN** the user opens Setup from the Settings root
- **THEN** the screen displays shared `targetLanguage`, `userLanguage`, and `cefrLevel`, Live Tutor provider/model/key controls, Chat STT/TTS/voice/Agent/auto-play/key controls, separate readiness status for Live Tutor and Chat, and a reasoning-effort picker row below the STS Model, Summarization Model, and Chat Agent Model rows

#### Scenario: Prompt sub-screen renders editor and history
- **WHEN** the user selects Prompt
- **THEN** a dedicated screen provides separate additional system prompt editors (each with Save, Reset to default, and Clear actions) and histories for Live Tutor and Chat

#### Scenario: Stats sub-screen renders usage
- **WHEN** the user selects Stats
- **THEN** a dedicated screen displays Live, Chat, and Total elevated cards with Today, This month, and Total usage units and USD costs

#### Scenario: Selecting a provider from the provider picker list
- **WHEN** the user taps the Provider row to open the provider picker list and selects a provider
- **THEN** the list shows each available provider with its key-configured status badge, updates `providerId`, resets `modelName` to that provider's default if the previous model is unavailable, and closes the picker

#### Scenario: Selecting a model from the model picker list
- **WHEN** the user taps any model row to open the model picker, optionally searches or adds a custom model, and selects an entry
- **THEN** the picker displays each model's current USD cost, updates the selected model setting, and closes the picker

#### Scenario: Reasoning-effort picker lists only supported efforts
- **WHEN** the user taps a reasoning-effort row for a role whose selected model supports reasoning effort
- **THEN** the picker dialog lists `Auto` plus exactly the efforts supported by the selected provider and model for that role, and selecting one updates that role's effort setting and closes the picker

#### Scenario: Reasoning-effort row is disabled for unsupported models
- **WHEN** the selected model for a role does not support reasoning effort (such as `grok-4.20-non-reasoning` as the summarization or Chat agent model)
- **THEN** that role's reasoning-effort row is disabled, displays "Unsupported", and does not open a picker

## ADDED Requirements

### Requirement: Per-role reasoning-effort persistence and reset on model switch
`AppSettings` SHALL persist the three reasoning-effort settings independently across application restarts on Android. Changing a role's provider or model SHALL reset that role's effort to `Auto` when the selected effort is not supported by the newly selected model; other roles' efforts SHALL remain unchanged.

#### Scenario: Selected reasoning efforts persist across restarts
- **WHEN** the user sets the STS voice effort to `Low`, the summarization effort to `Minimal`, and the Chat agent effort to `Medium`, then restarts the application
- **THEN** the repository emits all three previously saved effort values

#### Scenario: Switching to an unsupported model resets that role's effort
- **WHEN** the summarization effort is `High` and the user switches the summarization model to `grok-4.20-non-reasoning`
- **THEN** the summarization effort resets to `Auto`, the summarization reasoning-effort row displays "Unsupported", and the STS voice and Chat agent efforts are unchanged

#### Scenario: Switching models keeps a still-supported effort
- **WHEN** the Chat agent effort is `Low` and the user switches the Chat agent model to another model that also supports `Low`
- **THEN** the Chat agent effort remains `Low` after the switch
