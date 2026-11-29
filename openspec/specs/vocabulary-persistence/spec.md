# vocabulary-persistence Specification

## Purpose

Provides durable local SQLite persistence for tracked vocabulary items and their timestamped practice logs, supporting case-insensitive per-language deduplication, session-ready retrieval, and word reset or deletion.

## Requirements

### Requirement: Persist vocabulary items with reinforcement metadata
The system SHALL persist each tracked vocabulary item with `id`, `term`, `targetLanguage`, `userLanguage`, `explanation`, `status` (`ACTIVE_TARGETING` or `MAINTENANCE`), `practiceCount`, `maintenanceIntervalDays`, `createdAt`, `lastPracticedAt`, and `nextDueAt`.

#### Scenario: Newly added word is persisted with initial metadata
- **WHEN** an unknown word is added for target language `es` and user language `en` at timestamp `T0`
- **THEN** the persisted item has non-empty `id`, `status = ACTIVE_TARGETING`, `practiceCount = 0`, `maintenanceIntervalDays = 0`, `createdAt = T0`, `lastPracticedAt = null`, and `nextDueAt = T0`

### Requirement: Persist timestamped practice logs per vocabulary item
The system SHALL persist each practice occurrence as a `VocabularyPracticeLog` record containing `id`, `vocabularyItemId`, `practicedAt`, and an optional `contextNote`.

#### Scenario: Practice log references parent vocabulary item
- **WHEN** a practice event is recorded for an existing vocabulary item at timestamp `T1` with context note `"Used in cafe roleplay"`
- **THEN** a `VocabularyPracticeLog` row is stored linked to that item's `id` with `practicedAt = T1` and `contextNote = "Used in cafe roleplay"`

#### Scenario: Deleting a vocabulary item removes its practice logs
- **WHEN** a vocabulary item is deleted from local storage
- **THEN** the item and all associated `VocabularyPracticeLog` rows are removed

### Requirement: Case-insensitive deduplication per target language
The system SHALL deduplicate vocabulary items case-insensitively on `(term, targetLanguage)` after trimming surrounding whitespace, while allowing the same term in different target languages.

#### Scenario: Duplicate term with different casing in same target language
- **WHEN** `"Madrugada"` is already persisted for `es` and `"  madrugada "` is added for `es`
- **THEN** no duplicate `VocabularyItem` row is created for `es`

#### Scenario: Same term in different target languages
- **WHEN** `"gift"` is persisted for `en` and `"gift"` is added for `de`
- **THEN** two distinct `VocabularyItem` rows exist, one per target language

### Requirement: Query session-ready vocabulary for a target language
The system SHALL provide a `getWordsForSession(targetLanguage, now, activeLimit, maintenanceDueLimit)` query returning `ACTIVE_TARGETING` items up to `activeLimit` and `MAINTENANCE` items whose `nextDueAt <= now` up to `maintenanceDueLimit`.

#### Scenario: Session query excludes future maintenance items
- **WHEN** `getWordsForSession("es", now = T1, activeLimit = 5, maintenanceDueLimit = 3)` is called with 2 active items, 1 maintenance item due at `T0 <= T1`, and 1 maintenance item due at `T2 > T1`
- **THEN** the result contains the 2 active items and only the 1 due maintenance item

#### Scenario: Session query respects per-bucket limits
- **WHEN** `getWordsForSession` is called with `activeLimit = 2` and `maintenanceDueLimit = 1` while 4 active and 3 due maintenance items exist
- **THEN** at most 2 active items and at most 1 due maintenance item are returned

### Requirement: Delete and reset persisted vocabulary items
The system SHALL support deleting a vocabulary item permanently and resetting an item's reinforcement progress back to `ACTIVE_TARGETING` with `practiceCount = 0`.

#### Scenario: Resetting an item clears progress and logs
- **WHEN** a user resets a vocabulary item at timestamp `T2`
- **THEN** its `status` becomes `ACTIVE_TARGETING`, `practiceCount = 0`, `maintenanceIntervalDays = 0`, `lastPracticedAt = null`, `nextDueAt = T2`, and its prior practice logs are cleared
