# Spec Delta

## MODIFIED Requirements

### Requirement: Per-feature entry builders assembled in the app shell
Each feature SHALL expose its navigation entry as an `EntryProviderScope<NavKey>` extension in its `presentation` package (`livetutorEntries`, `vocabularyEntries`, `settingsEntries`) receiving the `NavBackStack`, and `App.kt` SHALL assemble all three inside `entryProvider { … }` passed to `NavDisplay`. Features SHALL NOT import another feature's routes or screens; cross-feature navigation SHALL be expressed as callbacks from the app shell.

#### Scenario: Feature screens render through Navigation 3 entries
- **WHEN** the user selects Live Tutor, Vocabulary, or Settings
- **THEN** the corresponding feature's `EntryProviderScope` entry renders that feature's screen (Live Tutor placeholder, the functional Vocabulary management screen, or the Settings configuration screen)

### Requirement: Placeholder screens for each destination
Live Tutor SHALL render a distinct placeholder UI, defined in its feature's `presentation` package, that clearly identifies the destination while deferring live tutoring UI integration to a future change; Vocabulary and Settings SHALL render their functional screens.

#### Scenario: Each destination shows distinct identifying placeholder content
- **WHEN** the user visits Live Tutor, Vocabulary, and Settings in turn
- **THEN** Live Tutor renders a clear placeholder title and status description, Vocabulary renders the interactive vocabulary tracking and reinforcement screen, and Settings renders the interactive tutor settings and credential management screen
