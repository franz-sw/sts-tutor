# Spec Delta

## MODIFIED Requirements

### Requirement: Compose Multiplatform Settings screen
The system SHALL provide a Compose Multiplatform Settings area wired into the Settings navigation entry. Its root SHALL list Setup, Prompt, and Stats rows. Setup SHALL contain session configuration and API key controls with readiness and inline feedback. Prompt SHALL contain the additional system prompt editor and history. Stats SHALL contain per-model usage. Selecting a row SHALL open its dedicated sub-screen.

#### Scenario: Settings root shows section list
- **WHEN** the user navigates to the Settings tab
- **THEN** the root displays Setup, Prompt, and Stats rows instead of one combined settings form

#### Scenario: Settings screen renders current configuration and readiness status
- **WHEN** the user opens Setup from the Settings root
- **THEN** the screen displays the current `targetLanguage`, `userLanguage`, `cefrLevel`, `providerId`, `modelName` with provider/model selectors reflecting the selection, masked API key status, and whether the app is ready for a live session

#### Scenario: Prompt sub-screen renders editor and history
- **WHEN** the user selects Prompt
- **THEN** a dedicated screen displays the additional system prompt field with Save, Reset to default, and Clear actions, plus the prompt history

#### Scenario: Stats sub-screen renders usage
- **WHEN** the user selects Stats
- **THEN** a dedicated screen displays per-model daily, monthly, and total usage

### Requirement: Dedicated Usage section at bottom of Settings
The system SHALL provide a Stats sub-screen reachable from the Settings root that displays daily, monthly, and total usage duration for each tracked model.

#### Scenario: Usage card shows daily, monthly, and total per model
- **WHEN** usage has been recorded for one or more models and the user opens Stats from Settings
- **THEN** the Stats screen lists each model with its formatted Today, This month, and Total usage durations

## ADDED Requirements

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