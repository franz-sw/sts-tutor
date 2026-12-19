# Spec Delta

## MODIFIED Requirements

### Requirement: Tutor settings data model and defaults
The system SHALL define a platform-agnostic `AppSettings` model containing `targetLanguage`, `userLanguage`, `cefrLevel` (`A1`, `A2`, `B1`, `B2`, `C1`, `C2`), `providerId`, `modelName`, and `includeVocabularyInSession`, with defaults of `B1` for `cefrLevel`, `grok_voice` for `providerId`, `grok-voice-3.0` for `modelName`, and `true` for `includeVocabularyInSession`.

#### Scenario: Initial settings use safe defaults
- **WHEN** the application starts with no previously saved preferences
- **THEN** the active settings report `cefrLevel` as `B1`, `providerId` as `grok_voice`, `modelName` as `grok-voice-3.0`, and `includeVocabularyInSession` as `true`

### Requirement: Non-sensitive settings persistence across restarts
The system SHALL persist non-sensitive `AppSettings` fields, including `includeVocabularyInSession`, locally on Android so that saved preferences survive application restarts without storing API credentials in the non-sensitive preferences store.

#### Scenario: Saved preferences survive process restart
- **WHEN** the user saves `targetLanguage`, `userLanguage`, `cefrLevel`, `providerId`, and `modelName` and restarts the application
- **THEN** the repository emits the previously saved `AppSettings` values upon startup

#### Scenario: Vocabulary inclusion choice survives process restart
- **WHEN** the user sets `includeVocabularyInSession` to `false` and restarts the application
- **THEN** the repository emits `includeVocabularyInSession` as `false` upon startup