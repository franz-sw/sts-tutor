# Spec Delta

## ADDED Requirements

### Requirement: Pre-session additional prompt inclusion control
When no tutoring session is active, the Live Tutor screen SHALL display a `useAdditionalSystemPrompt` checkbox labelled "Use additional prompt" directly below the "Include vocabulary in this session" checkbox, with both checkboxes stacked vertically and aligned by their left edges. The checkbox SHALL reflect the persisted preference, SHALL persist changes across app restarts, and SHALL be hidden while a session is connecting or connected.

#### Scenario: Both pre-session checkboxes align vertically on the left when idle
- **WHEN** the user views the Live Tutor screen with no active session
- **THEN** "Use additional prompt" appears directly below "Include vocabulary in this session" with both checkboxes left-aligned, and both checkboxes are hidden while connecting or connected

#### Scenario: Toggled additional prompt preference survives restart
- **WHEN** the user unchecks "Use additional prompt" and restarts the application
- **THEN** the checkbox remains unchecked

### Requirement: Post-session summarization control with loading and error states
When a tutoring session ends with captured conversation activity, the Live Tutor screen SHALL display a "Summarize Session" action. The control SHALL show a loading indicator and remain disabled while waiting for pending final transcript events or while generating the summary, and SHALL display an error message if summarization fails.

#### Scenario: Summarize button shows loading while finalizing transcript or generating
- **WHEN** a session has just ended and pending transcript events are still arriving or the summary request is in flight
- **THEN** the "Summarize Session" control displays a loading indicator and prevents duplicate requests

#### Scenario: Successful summarization hides the summarize action and confirms completion
- **WHEN** the user taps "Summarize Session" and summarization succeeds
- **THEN** the summary is saved and the post-session summarize action clears or shows completion feedback without errors

#### Scenario: Summarization error is displayed to the user
- **WHEN** summarization fails due to a provider or network error
- **THEN** the Live Tutor screen displays the error message and allows retrying summarization

### Requirement: Pre-session previous session selector and truncated summary preview
When no tutoring session is active and no minor-issue feedback cards are displayed, the Live Tutor screen SHALL show a button in the feedback hints area to select a previous summarized session. Tapping it SHALL open a bottom sheet listing saved summaries matching the current `targetLanguage` (with topic, timestamp, and preview). When a previous session is selected, its summary SHALL be displayed truncated in place of the button, with controls to change or clear the selection.

#### Scenario: Selecting a previous session from the bottom sheet
- **WHEN** the user taps the previous-session button while idle
- **THEN** a bottom sheet opens displaying saved summaries for the active `targetLanguage` only, and selecting one closes the sheet and replaces the button with the truncated summary

#### Scenario: Clearing a selected previous session restores the selector button
- **WHEN** a previous session summary is displayed in the hints area and the user taps Clear
- **THEN** the selected previous session is cleared and the selector button is displayed again

#### Scenario: Active session hides the previous-session selector
- **WHEN** a tutoring session starts
- **THEN** the pre-session selector button or summary preview is replaced by the live minor-feedback feed area
