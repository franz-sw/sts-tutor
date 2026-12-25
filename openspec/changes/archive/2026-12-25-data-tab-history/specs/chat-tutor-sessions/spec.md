# Spec Delta

## ADDED Requirements

### Requirement: Target-language-filtered observation and bulk deletion of Chat sessions
The Chat session repository SHALL support observing saved sessions filtered by `targetLanguage` (ordered most-recently-updated first) and deleting all saved sessions and their associated local audio files for a given `targetLanguage`.

#### Scenario: Observing sessions by target language excludes other languages
- **WHEN** saved sessions exist for `de` and `fr` and the caller observes sessions for `de`
- **THEN** only `de` sessions are emitted, ordered by `updatedAtEpochMs` descending

#### Scenario: Bulk deletion removes sessions and audio files only for the target language
- **WHEN** saved sessions with audio files exist for `de` and `fr` and bulk deletion is invoked for `de`
- **THEN** all `de` sessions, their messages, and their audio files are deleted while `fr` sessions and audio files remain intact
