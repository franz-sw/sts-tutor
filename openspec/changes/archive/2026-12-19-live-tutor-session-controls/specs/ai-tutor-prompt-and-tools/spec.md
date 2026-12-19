# Spec Delta

## MODIFIED Requirements

### Requirement: Pedagogical conversation and error-handling rules in prompt
The generated instructions SHALL direct the tutor to converse in the target language, correct major errors verbally, and report minor slips silently via `report_minor_issue`. When `includeVocabularyInSession` is enabled, they SHALL also direct the tutor to explain unknown words, call `save_unknown_vocabulary`, and reinforce tracked vocabulary; when disabled, they SHALL omit all vocabulary-saving and reinforcement guidance.

#### Scenario: Prompt distinguishes major verbal correction from silent minor reporting
- **WHEN** instructions are built for any CEFR level
- **THEN** the prompt explicitly instructs verbal correction for major grammatical or comprehension-blocking errors and silent `report_minor_issue` tool calls (written in the user's native language) without verbal interruption for minor slips

#### Scenario: Vocabulary-enabled prompt directs saving and reinforcement
- **WHEN** instructions are built while `includeVocabularyInSession` is enabled
- **THEN** the prompt directs the tutor to call `save_unknown_vocabulary` for unknown words and includes the vocabulary reinforcement guidance

#### Scenario: Vocabulary-disabled prompt omits vocabulary tool guidance
- **WHEN** instructions are built while `includeVocabularyInSession` is disabled
- **THEN** the prompt does not mention `save_unknown_vocabulary` or `log_vocabulary_practice` and contains no vocabulary reinforcement section