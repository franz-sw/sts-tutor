# Spec Delta

## ADDED Requirements

### Requirement: Single and target-language bulk deletion of saved session summaries
The session summary repository SHALL support deleting a single saved summary by `id` and deleting all saved summaries for a given `targetLanguage`.

#### Scenario: Deleting a summary by ID removes only that summary
- **WHEN** two summaries exist for `de` and deletion is invoked for one summary's `id`
- **THEN** only the targeted summary is removed and the other remains persisted

#### Scenario: Deleting all summaries for a target language preserves other languages
- **WHEN** summaries exist for `de` and `es` and bulk deletion is invoked for `de`
- **THEN** all `de` summaries are removed while `es` summaries remain intact
