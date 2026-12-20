# tutor-settings Specification

## Purpose

Manages tutor preferences (target language, user native language, CEFR level, speech-to-speech provider, and model name), non-sensitive local persistence, reactive session-readiness state, and the Compose Multiplatform Settings screen.

## Requirements

### Requirement: Tutor settings data model and defaults
The system SHALL define a platform-agnostic `AppSettings` model containing `targetLanguage`, `userLanguage`, `cefrLevel` (`A1`, `A2`, `B1`, `B2`, `C1`, `C2`), `providerId`, `modelName`, and `includeVocabularyInSession`, with defaults of `B1` for `cefrLevel`, `grok_voice` for `providerId`, `grok-voice-3.0` for `modelName`, and `true` for `includeVocabularyInSession`.

#### Scenario: Initial settings use safe defaults
- **WHEN** the application starts with no previously saved preferences
- **THEN** the active settings report `cefrLevel` as `B1`, `providerId` as `grok_voice`, `modelName` as `grok-voice-3.0`, and `includeVocabularyInSession` as `true`

### Requirement: Target and user language configuration with preset and custom ISO support
The system SHALL allow users to select both `targetLanguage` (language being learned) and `userLanguage` (native/interface language for error explanations and fallback teaching) from curated presets (including English, Hungarian, Spanish, French, and German) or by entering a custom language name or ISO code.

#### Scenario: User selects preset target and user languages
- **WHEN** the user selects Spanish as `targetLanguage` and English as `userLanguage`
- **THEN** the settings store updates both language fields and reflects them in the Settings UI

#### Scenario: User enters a custom ISO language code
- **WHEN** the user enters a custom non-empty language code (such as `ja` or `pt-BR`) for `targetLanguage`
- **THEN** the system accepts and persists the custom value as `targetLanguage`

#### Scenario: Blank language value is rejected
- **WHEN** the user attempts to save a blank `targetLanguage` or `userLanguage`
- **THEN** the system displays validation feedback and does not persist the invalid blank value

### Requirement: CEFR level, provider, and model configuration
The system SHALL allow users to select any CEFR level from `A1` through `C2`, select a speech-to-speech `providerId` from the available provider list, and select a `modelName` from the selected provider's supported model list, without free-text entry for provider or model.

#### Scenario: User updates CEFR level and model name
- **WHEN** the user changes `cefrLevel` to `B2` and selects a supported `modelName` for the active provider
- **THEN** the updated `cefrLevel` and `modelName` are persisted and emitted to observers

#### Scenario: Blank model name is rejected
- **WHEN** the user attempts to persist a blank or unsupported `modelName`
- **THEN** the system displays validation feedback and retains the previous valid `modelName`

#### Scenario: Selecting a provider refreshes the model list
- **WHEN** the user selects a different `providerId`
- **THEN** the system offers only that provider's supported models, and resets `modelName` to that provider's default when the current model is not supported

### Requirement: Non-sensitive settings persistence across restarts
The system SHALL persist non-sensitive `AppSettings` fields, including `includeVocabularyInSession`, locally on Android so that saved preferences survive application restarts without storing API credentials in the non-sensitive preferences store.

#### Scenario: Saved preferences survive process restart
- **WHEN** the user saves `targetLanguage`, `userLanguage`, `cefrLevel`, `providerId`, and `modelName` and restarts the application
- **THEN** the repository emits the previously saved `AppSettings` values upon startup

#### Scenario: Vocabulary inclusion choice survives process restart
- **WHEN** the user sets `includeVocabularyInSession` to `false` and restarts the application
- **THEN** the repository emits `includeVocabularyInSession` as `false` upon startup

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

### Requirement: Dedicated Usage section at bottom of Settings
The system SHALL provide a Stats sub-screen reachable from the Settings root that displays daily, monthly, and total usage duration for each tracked model.

#### Scenario: Usage card shows daily, monthly, and total per model
- **WHEN** usage has been recorded for one or more models and the user opens Stats from Settings
- **THEN** the Stats screen lists each model with its formatted Today, This month, and Total usage durations

### Requirement: Optional additional system prompt setting
Settings SHALL provide a multiline **Additional System Prompt** field with **Save**, **Reset to default**, and **Clear** actions. The setting SHALL use a built-in English default when no value has been saved. Saved values, including an explicit empty value, SHALL survive app restarts. A blank prompt SHALL be valid and SHALL NOT affect session readiness.

#### Scenario: No saved prompt uses the English default
- **WHEN** the user opens Settings with no saved value for this setting, including after upgrading from a version without it
- **THEN** the field shows the built-in default: “If the user opens with a specific topic, address it immediately without an introduction or opening remarks.”

#### Scenario: Saved custom text survives a restart
- **WHEN** the user saves custom multiline text and restarts the app
- **THEN** Settings shows the saved text with its line breaks preserved

#### Scenario: Clearing or saving a blank prompt keeps it empty
- **WHEN** the user selects **Clear** or saves empty or whitespace-only text, then restarts the app
- **THEN** Settings shows an empty field, does not restore the default, and does not change session readiness on account of the empty field

#### Scenario: Reset restores the English default
- **WHEN** the user selects **Reset to default** after saving custom text or clearing the prompt
- **THEN** Settings immediately shows the built-in English text and still shows it after a restart

### Requirement: Additional system prompt history
The system SHALL persist custom additional system prompts in a most-recently-saved-first history. Saving a non-blank prompt that differs from the built-in default SHALL add it or move the existing identical entry to the top. Blank saves, Clear, and Reset to default SHALL NOT add entries.

#### Scenario: Saved custom prompt appears in history
- **WHEN** the user saves a non-blank custom additional system prompt
- **THEN** it appears as the first history entry and remains available after an app restart

#### Scenario: Duplicate save does not create a duplicate entry
- **WHEN** the user saves text identical to an existing history entry
- **THEN** the history contains one entry for that text, moved to the top

#### Scenario: Blank save, Clear, and Reset do not add history
- **WHEN** the user saves blank or whitespace-only text, selects Clear, or selects Reset to default
- **THEN** no history entry is added

#### Scenario: Selecting history applies immediately
- **WHEN** the user taps a history entry
- **THEN** its text becomes the active additional system prompt for the next live session and is shown in the editor

#### Scenario: Deleting a history entry preserves the active prompt
- **WHEN** the user deletes a history entry
- **THEN** the entry is removed, the deletion persists across an app restart, and the active prompt and editor text remain unchanged

#### Scenario: No saved custom prompts
- **WHEN** no custom additional system prompt has been saved
- **THEN** the Prompt screen shows an empty history state

### Requirement: API key draft isolation across provider switches
Switching the active provider SHALL clear any unsaved API key draft and reset API key visibility to masked so credentials entered for one provider are not carried over to another.

#### Scenario: Switching providers clears unsaved API key draft
- **WHEN** the user types an unsaved API key into the draft field (and optionally toggles visibility) and then switches to a different provider
- **THEN** the API key draft is cleared, visibility is reset to masked, and the API Key card displays `"Configured"` or `"Not configured"` for the newly selected provider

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
