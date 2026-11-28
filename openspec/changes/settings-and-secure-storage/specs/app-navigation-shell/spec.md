# Spec Delta

## MODIFIED Requirements

### Requirement: Per-feature entry builders assembled in the app shell
Each feature SHALL expose its navigation entry as an `EntryProviderScope<NavKey>` extension in its `presentation` package (`livetutorEntries`, `vocabularyEntries`, `settingsEntries`) receiving the `NavBackStack`, and `App.kt` SHALL assemble all three inside `entryProvider { … }` passed to `NavDisplay`. Features SHALL NOT import another feature's routes or screens; cross-feature navigation SHALL be expressed as callbacks from the app shell.

#### Scenario: Feature screens render through Navigation 3 entries
- **WHEN** the user selects Live Tutor, Vocabulary, or Settings
- **THEN** the corresponding feature's `EntryProviderScope` entry renders that feature's screen (Live Tutor and Vocabulary placeholders, or the Settings configuration screen)

### Requirement: Placeholder screens for each destination
Live Tutor and Vocabulary SHALL render distinct placeholder UIs, defined in their respective feature's `presentation` package, that clearly identify each destination while deferring live audio and vocabulary persistence to future changes; Settings SHALL render the functional Settings configuration screen.

#### Scenario: Each destination shows distinct identifying placeholder content
- **WHEN** the user visits Live Tutor, Vocabulary, and Settings in turn
- **THEN** Live Tutor and Vocabulary render clear placeholder titles and status descriptions, and Settings renders the interactive tutor settings and credential management screen
