# data-tab-history Specification

## Purpose

Provides segmented navigation inside the Data tab (`Vocabulary | Chat | Live`) so users can browse, inspect, and delete their target-language Chat sessions and Live session summaries separately with confirmation dialogs.

## Requirements

### Requirement: Segmented Data tab sections for Vocabulary, Chat, and Live history
The Data tab SHALL display a segmented selector with three sections—`Vocabulary`, `Chat`, and `Live`—alongside the active target language indicator, switching the displayed content without leaving the Data tab.

#### Scenario: Switching between Data tab sections
- **WHEN** the user selects the `Chat` or `Live` segment on the Data tab
- **THEN** the Data tab displays that section's history list for the active target language while keeping the segmented selector visible

#### Scenario: Vocabulary segment preserves existing vocabulary management
- **WHEN** the `Vocabulary` segment is selected on the Data tab
- **THEN** the Vocabulary filter chips and tracked word cards function as before

### Requirement: Target-language-filtered Chat history list with session opening
The `Chat` section of the Data tab SHALL list saved Chat sessions matching the active target language ordered most-recently-updated first, and tapping a session card SHALL navigate to the Chat tab and open that saved session.

#### Scenario: Chat history shows only sessions for the active target language
- **WHEN** saved Chat sessions exist for both `de` and `es` while the active target language is `de`
- **THEN** only `de` Chat sessions are shown in the Data tab's `Chat` section

#### Scenario: Tapping a Chat history item opens it in the Chat tab
- **WHEN** the user taps a saved Chat session card in the Data tab's `Chat` section
- **THEN** the app switches to the Chat tab with that saved session loaded and active

#### Scenario: Empty state shown when no Chat sessions exist for target language
- **WHEN** no saved Chat sessions exist for the active target language
- **THEN** the `Chat` section renders an empty-state message

### Requirement: Target-language-filtered Live history list with expandable summaries
The `Live` section of the Data tab SHALL list saved Live session summaries matching the active target language ordered newest-first, showing topic and timestamp by default and expanding or collapsing the full summary text when the card is tapped.

#### Scenario: Tapping a Live summary card toggles full summary text
- **WHEN** the user taps a collapsed Live session summary card
- **THEN** the card expands to display the full `summary` text, and tapping it again collapses it

#### Scenario: Empty state shown when no Live summaries exist for target language
- **WHEN** no saved Live session summaries exist for the active target language
- **THEN** the `Live` section renders an empty-state message

### Requirement: Confirmation-gated single-item and bulk deletion for Chat and Live history
Each item in the `Chat` and `Live` sections SHALL provide a Delete action, and each non-empty section SHALL provide a `Delete All` action; every single-item and `Delete All` action SHALL require confirmation via an alert dialog before deleting data.

#### Scenario: Deleting a single Chat session after confirmation
- **WHEN** the user taps Delete on a Chat session in the Data tab and confirms the dialog
- **THEN** the session, its messages, and its local audio files are permanently deleted and removed from the list

#### Scenario: Canceling a delete dialog preserves data
- **WHEN** the user taps Delete or `Delete All` in either `Chat` or `Live` and dismisses or cancels the confirmation dialog
- **THEN** no sessions or summaries are deleted

#### Scenario: Deleting all Live summaries for the active target language after confirmation
- **WHEN** the user taps `Delete All` in the `Live` section and confirms the dialog while summaries exist for `de` and `es` and the active target language is `de`
- **THEN** all `de` Live summaries are deleted while `es` Live summaries remain intact
