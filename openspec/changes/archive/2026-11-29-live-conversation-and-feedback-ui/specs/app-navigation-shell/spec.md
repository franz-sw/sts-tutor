# Spec Delta

## MODIFIED Requirements

### Requirement: Per-feature entry builders assembled in the app shell
Each feature SHALL expose its navigation entry as an `EntryProviderScope<NavKey>` extension in its `presentation` package (`livetutorEntries`, `vocabularyEntries`, `settingsEntries`) receiving the `NavBackStack` and any app-shell callbacks, and `App.kt` SHALL assemble all three inside `entryProvider { … }` passed to `NavDisplay`. Features SHALL NOT import another feature's routes or screens; cross-feature navigation SHALL be expressed as callbacks from the app shell.

#### Scenario: Feature screens render through Navigation 3 entries
- **WHEN** the user selects Live Tutor, Vocabulary, or Settings
- **THEN** the corresponding feature's `EntryProviderScope` entry renders that feature's functional screen (Live Tutor, Vocabulary management, or Settings configuration)

#### Scenario: Live Tutor navigates to Settings via app-shell callback
- **WHEN** the Live Tutor screen invokes its `onNavigateToSettings` callback
- **THEN** the app shell switches the active top-level destination to `SettingsRoute`

### Requirement: Placeholder screens for each destination
Live Tutor, Vocabulary, and Settings SHALL each render their functional screens defined in their respective feature's `presentation` package.

#### Scenario: Each destination shows distinct identifying placeholder content
- **WHEN** the user visits Live Tutor, Vocabulary, and Settings in turn
- **THEN** Live Tutor renders the interactive voice tutoring and feedback screen, Vocabulary renders the interactive vocabulary tracking and reinforcement screen, and Settings renders the interactive tutor settings and credential management screen
