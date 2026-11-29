# vocabulary-reinforcement Specification

## Purpose

Defines the spaced-reinforcement rules governing how unknown vocabulary items enter active targeting, log practice exposures, transition to maintenance after 3 hits, and schedule progressive cooldown intervals.

## Requirements

### Requirement: Adding an unknown word initializes or reactivates active targeting
The reinforcement engine SHALL initialize new unknown words in `ACTIVE_TARGETING` with `practiceCount = 0` and `nextDueAt = now`. When an identical term for the same target language already exists in `MAINTENANCE`, re-adding it as unknown SHALL reactivate it to `ACTIVE_TARGETING` with `practiceCount = 0`, `maintenanceIntervalDays = 0`, and `nextDueAt = now`.

#### Scenario: New unknown word enters active targeting
- **WHEN** a new term `"sobremesa"` is added for `es` at timestamp `T0`
- **THEN** the item is stored with `status = ACTIVE_TARGETING`, `practiceCount = 0`, and `nextDueAt = T0`

#### Scenario: Active word re-added keeps active progress
- **WHEN** `"sobremesa"` is already in `ACTIVE_TARGETING` with `practiceCount = 2` and is added again with an updated explanation
- **THEN** the item remains in `ACTIVE_TARGETING` with `practiceCount = 2` and its explanation is updated if non-blank

#### Scenario: Maintenance word re-encountered as unknown is reactivated
- **WHEN** `"sobremesa"` is in `MAINTENANCE` and is added as an unknown word at timestamp `T5`
- **THEN** the item transitions back to `ACTIVE_TARGETING` with `practiceCount = 0`, `maintenanceIntervalDays = 0`, and `nextDueAt = T5`

### Requirement: Recording practice logs timestamp and increments count
Each recorded practice event SHALL insert a `VocabularyPracticeLog` entry with `practicedAt = now` and optional `contextNote`, increment `practiceCount` by 1, and set `lastPracticedAt = now`.

#### Scenario: First practice increments count while staying active
- **WHEN** an `ACTIVE_TARGETING` item with `practiceCount = 0` is practiced at `T1`
- **THEN** a practice log is recorded with `practicedAt = T1`, `practiceCount` becomes `1`, `lastPracticedAt` becomes `T1`, and `status` remains `ACTIVE_TARGETING`

### Requirement: Transition to maintenance on third practice hit
While `practiceCount < 3`, a vocabulary item SHALL remain in `ACTIVE_TARGETING`. When `practiceCount` reaches `3`, the engine SHALL transition the item to `MAINTENANCE`, set `maintenanceIntervalDays = 3`, and set `nextDueAt = now + 3 days`.

#### Scenario: Second practice keeps item in active targeting
- **WHEN** an `ACTIVE_TARGETING` item with `practiceCount = 1` is practiced at `T2`
- **THEN** `practiceCount` becomes `2` and `status` remains `ACTIVE_TARGETING`

#### Scenario: Third practice transitions item to maintenance with initial cooldown
- **WHEN** an `ACTIVE_TARGETING` item with `practiceCount = 2` is practiced at `T3`
- **THEN** `practiceCount` becomes `3`, `status` becomes `MAINTENANCE`, `maintenanceIntervalDays` becomes `3`, and `nextDueAt` is set to `T3 + 3 days`

### Requirement: Progressive cooldown scheduling in maintenance
Each practice event recorded while an item is in `MAINTENANCE` SHALL log the timestamp, increment `practiceCount`, update `lastPracticedAt = now`, and advance `maintenanceIntervalDays` progressively along `3 -> 7 -> 14 -> 30` days (capped at 30), setting `nextDueAt = now + maintenanceIntervalDays`.

#### Scenario: Maintenance interval progresses from 3 to 7 to 14 to 30 days
- **WHEN** a `MAINTENANCE` item at interval `3` days is practiced at `T4`, then at `T5` (7d), then at `T6` (14d), then at `T7` (30d)
- **THEN** its `maintenanceIntervalDays` becomes `7` at `T4`, `14` at `T5`, `30` at `T6`, and remains `30` at `T7`, with `nextDueAt` set to `now + maintenanceIntervalDays` after each practice
