# vocabulary-management-ui Specification

## Purpose

Provides a Compose Multiplatform Vocabulary screen where users can inspect tracked words grouped or filtered by Active Targeting vs. Maintenance, view practice progress and scheduling dates, and reset or delete words.

## Requirements

### Requirement: Filter vocabulary items by Active Targeting and Maintenance
The Vocabulary screen SHALL display tracked words for the current target language and allow filtering by All, Active Targeting, or Maintenance status.

#### Scenario: Filtering shows only matching status items
- **WHEN** the user selects the `Active` filter while both `ACTIVE_TARGETING` and `MAINTENANCE` words exist
- **THEN** only `ACTIVE_TARGETING` words are displayed in the list

#### Scenario: Empty state shown when no words match
- **WHEN** no vocabulary items exist for the selected filter
- **THEN** the Vocabulary screen renders a clear empty-state message explaining that unknown words captured in tutoring sessions will appear here

### Requirement: Display practice progress and scheduling metadata per word
Each vocabulary item card SHALL display the term, explanation, status badge, practice progress (`X/3` for active items, total count for maintenance items), last practiced timestamp (or `"Never"` if unpracticed), and next due date.

#### Scenario: Active word displays X/3 progress
- **WHEN** an `ACTIVE_TARGETING` word with `practiceCount = 2` and `lastPracticedAt = T1` is rendered
- **THEN** the card shows `2/3`, its explanation, the formatted last practiced timestamp, and its due status

#### Scenario: Maintenance word displays next due date
- **WHEN** a `MAINTENANCE` word with `nextDueAt = T_future` is rendered
- **THEN** the card shows its `MAINTENANCE` status, practice count, last practiced timestamp, and formatted next due date

### Requirement: User can reset or delete a vocabulary item from the UI
The Vocabulary screen SHALL provide actions on each item to reset its progress back to `ACTIVE_TARGETING` (`0/3`) or delete it permanently (with confirmation for deletion).

#### Scenario: Resetting a word returns it to active targeting
- **WHEN** the user triggers Reset on a `MAINTENANCE` word
- **THEN** the word immediately updates to `ACTIVE_TARGETING` with `0/3` progress

#### Scenario: Deleting a word removes it after confirmation
- **WHEN** the user taps Delete on a word and confirms the dialog
- **THEN** the word is removed from local storage and disappears from the Vocabulary screen
