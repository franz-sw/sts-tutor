# Spec Delta

## MODIFIED Requirements

### Requirement: Three top-level app destinations
The app navigation shell SHALL expose exactly three top-level destinations: Live Tutor, Vocabulary, and Settings, each implemented as a `NavigationBar` item whose selected state reflects the active top-level destination. The `NavigationBar` SHALL remain visible when a Settings sub-screen is displayed, and Settings SHALL remain selected while any of its sub-screens is the current back-stack entry.

#### Scenario: Navigation chrome displays all three destinations
- **WHEN** the application root UI renders
- **THEN** the navigation shell presents selectable controls for Live Tutor, Vocabulary, and Settings

#### Scenario: Settings remains selected on a sub-screen
- **WHEN** the user opens Setup, Prompt, or Stats from Settings
- **THEN** the bottom navigation remains visible and Settings is shown as the selected destination

## ADDED Requirements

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