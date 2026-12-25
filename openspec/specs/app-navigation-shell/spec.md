# app-navigation-shell Specification

## Purpose

Defines the top-level Compose Multiplatform navigation shell for STS Tutor, built on Navigation 3 with object-based type-safe routes, providing persistent navigation between the three primary app destinations with placeholder screens for initial development.

## Requirements

### Requirement: Navigation 3 object routes for top-level destinations
The app navigation shell SHALL use Navigation 3 exclusively (no Navigation 2 `NavController`/`NavHost`). Each top-level destination SHALL be a `@Serializable data object` implementing `NavKey` under `AppRoute` in `core/presentation/navigation/`: `LiveTutorRoute`, `ChatRoute`, `VocabularyRoute`, and `SettingsRoute`, rendered via `NavDisplay` and `entryProvider`.

#### Scenario: Navigation shell is Navigation 3 object-based
- **WHEN** the repository source tree and `shared/module.yaml` are inspected
- **THEN** navigation depends on `org.jetbrains.androidx.navigation3:navigation3-ui`, all four top-level destinations are `@Serializable data object`s implementing `NavKey`, and no `NavController`, `NavHost`, `composable<T>`, or `toRoute()` usage exists

### Requirement: Back stack initialized with Live Tutor and restoration configuration
The app navigation shell SHALL create its back stack with `rememberNavBackStack(navConfig, LiveTutorRoute)`, where `navConfig` is a `SavedStateConfiguration` registering every `NavKey` subtype via `polymorphic(NavKey::class) { subclassesOfSealed() }`, so the stack survives configuration changes and process-death restoration.

#### Scenario: Cold launch opens on Live Tutor route
- **WHEN** the user launches the application for the first time in a session
- **THEN** the back stack's initial key is `LiveTutorRoute` and the Live Tutor placeholder screen is visible

### Requirement: Per-feature entry builders assembled in the app shell
Each feature SHALL expose its navigation entry as an `EntryProviderScope<NavKey>` extension in its `presentation` package (`livetutorEntries`, `chatEntries`, `vocabularyEntries`, `settingsEntries`) receiving the `NavBackStack` and any app-shell callbacks, and `App.kt` SHALL assemble all four inside `entryProvider { … }` passed to `NavDisplay`. Features SHALL NOT import another feature's routes or screens; cross-feature navigation SHALL be expressed as callbacks from the app shell.

#### Scenario: Feature screens render through Navigation 3 entries
- **WHEN** the user selects Live, Chat, Data, or Settings
- **THEN** the corresponding feature's `EntryProviderScope` entry renders that feature's functional screen (Live Tutor, Chat, Vocabulary/Data management, or Settings configuration)

#### Scenario: Live Tutor navigates to Settings via app-shell callback
- **WHEN** the Live Tutor screen invokes its `onNavigateToSettings` callback
- **THEN** the app shell switches the active top-level destination to `SettingsRoute`

#### Scenario: Chat navigates to Settings via app-shell callback
- **WHEN** the Chat screen invokes its `onNavigateToSettings` callback
- **THEN** the app shell switches the active top-level destination to `SettingsRoute`

### Requirement: Settings sub-screen routes and back navigation
The system SHALL define serializable routes for the Settings root, Setup, Prompt, and Stats screens under the `AppRoute` hierarchy and register them in the Settings entry provider. Selecting a Settings root row SHALL push the corresponding sub-route onto the `NavBackStack`. System back SHALL pop the sub-route and reveal the Settings root list.

#### Scenario: Opening a settings sub-screen pushes its route
- **WHEN** the user taps Setup on the Settings root
- **THEN** the Setup route is added to the back stack and the Setup screen is displayed

#### Scenario: System back returns to the Settings root
- **WHEN** the user is on a Settings sub-screen and triggers system back
- **THEN** the sub-route is popped and the Settings root list is displayed

#### Scenario: Settings tab from a sub-screen resets to the root
- **WHEN** the user is on a Settings sub-screen and taps Settings in the bottom navigation
- **THEN** the back stack is reset to the Settings root route and the root list is displayed

### Requirement: Switching between top-level destinations
The app navigation shell SHALL update the active destination and displayed placeholder screen when the user selects any top-level destination by installing the selected route as the back stack (clearing prior entries), and SHALL keep the current destination active without resetting or crashing if the already-selected destination is selected again.

#### Scenario: User navigates from Live Tutor to Vocabulary
- **WHEN** the user is on Live Tutor and selects Vocabulary
- **THEN** `VocabularyRoute` becomes the top of the back stack and the Vocabulary placeholder screen is displayed

#### Scenario: User navigates to Settings and returns to Live Tutor
- **WHEN** the user selects Settings and then selects Live Tutor
- **THEN** Settings placeholder content is displayed first, followed by Live Tutor placeholder content when Live Tutor is selected

#### Scenario: Reselecting the active destination is a no-op
- **WHEN** the user selects the destination that is already active
- **THEN** that destination remains active and its screen remains displayed without error

### Requirement: Placeholder screens for each destination
Live, Chat, Data (Vocabulary), and Settings SHALL each render their functional screens defined in their respective feature's `presentation` package.

#### Scenario: Each destination shows distinct identifying placeholder content
- **WHEN** the user visits Live, Chat, Data, and Settings in turn
- **THEN** Live renders the interactive live voice tutoring screen, Chat renders the interactive voice-message chat screen, Data renders the interactive vocabulary tracking and reinforcement screen, and Settings renders the interactive tutor settings and credential management screen

### Requirement: Four top-level app destinations
The app navigation shell SHALL expose exactly four top-level destinations in order: **Live** (`LiveTutorRoute`), **Chat** (`ChatRoute`), **Data** (`VocabularyRoute`), and **Settings** (`SettingsRoute`), each as a `NavigationBar` item reflecting the active destination. The `NavigationBar` SHALL remain visible on Settings sub-screens with Settings selected.

#### Scenario: Navigation chrome displays all four destinations
- **WHEN** the application root UI renders
- **THEN** the navigation shell presents selectable controls labeled Live, Chat, Data, and Settings in that order

#### Scenario: Settings remains selected on a sub-screen
- **WHEN** the user opens Setup, Prompt, or Stats from Settings
- **THEN** the bottom navigation remains visible and Settings is shown as the selected destination
