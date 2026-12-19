# Spec Delta

## ADDED Requirements

### Requirement: Elapsed session counter
While a tutoring session is connecting or connected, the Live Tutor screen SHALL display an elapsed-time counter in the voice status area. The counter SHALL start from zero for each session, advance in whole seconds while connected, and reset when the session ends.

#### Scenario: Counter appears and advances during an active session
- **WHEN** the session transitions to connected and remains active for 65 seconds
- **THEN** the voice status area displays an elapsed counter of `1m 05s`

#### Scenario: Counter is not shown when no session is active
- **WHEN** the Live Tutor screen is idle with no connecting or connected session
- **THEN** no elapsed-session counter is displayed

#### Scenario: Counter restarts for a new session
- **WHEN** a session ends and the user later starts and connects a new session
- **THEN** the counter starts again from zero rather than continuing the previous session's elapsed time

### Requirement: Pre-session vocabulary inclusion control
When no tutoring session is active, the Live Tutor screen SHALL display an `includeVocabularyInSession` checkbox labelled "Include vocabulary in this session" below the Start Session control. The checkbox SHALL reflect the persisted preference, SHALL persist changes across app restarts, and SHALL be hidden while a session is connecting or connected.

#### Scenario: Checkbox reflects the persisted preference while idle
- **WHEN** the user opens Live Tutor with no active session and the saved `includeVocabularyInSession` value is `false`
- **THEN** an unchecked "Include vocabulary in this session" checkbox is displayed below the Start Session control

#### Scenario: Checkbox is hidden during an active session
- **WHEN** a tutoring session is connecting or connected
- **THEN** the vocabulary inclusion checkbox is not displayed

#### Scenario: Toggled preference survives restart
- **WHEN** the user changes the checkbox and restarts the application
- **THEN** the checkbox reflects the saved `includeVocabularyInSession` value

### Requirement: Newest minor-issue feedback stays visible
When a new minor-issue feedback card is added to the feed, the Live Tutor screen SHALL scroll the feed so the newest card is visible at the top, preserving newest-first ordering without interrupting the active voice session.

#### Scenario: New hint arrives while the user is scrolled down
- **WHEN** the user has scrolled down the minor-feedback feed and a new minor issue is reported
- **THEN** the feed scrolls to the top and the new card is visible as the first item

#### Scenario: Feed ordering remains newest-first after auto-scroll
- **WHEN** two minor issues are reported sequentially while the feed is visible
- **THEN** the second issue is displayed above the first after the feed scrolls to the top