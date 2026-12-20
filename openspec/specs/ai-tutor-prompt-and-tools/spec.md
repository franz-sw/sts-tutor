# ai-tutor-prompt-and-tools Specification

## Purpose

Defines dynamic CEFR-calibrated pedagogical prompt generation and the vendor-agnostic tool schemas and execution handlers for vocabulary tracking, practice logging, and silent minor-error feedback during live tutoring.

## Requirements

### Requirement: Dynamic CEFR-calibrated system prompt generation
The system SHALL generate session system instructions incorporating the target language, the user's native language, CEFR level (`A1`–`C2`) complexity and pacing guidelines, pedagogical conversation and error-correction rules, and any active targeting or due maintenance vocabulary.

#### Scenario: Beginner A1 prompt includes simplified pacing and native-language fallback
- **WHEN** instructions are built for target language `es`, user language `en`, and CEFR level `A1`
- **THEN** the prompt specifies short, simple sentences, slow clear pacing, basic everyday vocabulary, and permission to fall back briefly to `en` when comprehension fails

#### Scenario: Advanced C1 or C2 prompt encourages natural idiomatic speech
- **WHEN** instructions are built for CEFR level `C1` or `C2`
- **THEN** the prompt specifies natural native-like pace, complex grammar, nuanced idioms, and conducting conversation in the target language

#### Scenario: Active and due maintenance vocabulary are injected into prompt
- **WHEN** the session has active targeting words and due maintenance words
- **THEN** both word lists are included in the prompt with instructions to weave them naturally into conversation and call `log_vocabulary_practice` when practiced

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

### Requirement: Save unknown vocabulary tool schema and handler
The system SHALL expose and handle `save_unknown_vocabulary(term, explanation, context)` by persisting the term for the active target language and user language and returning a confirmation result to the voice session.

#### Scenario: Model invokes save_unknown_vocabulary
- **WHEN** the voice session emits a `save_unknown_vocabulary` tool call with `term`, `explanation`, and `context`
- **THEN** the system persists the word as unknown in vocabulary storage, emits a vocabulary activity notification, and submits a non-error `ToolCallResult` confirming the saved term

#### Scenario: Unknown vocabulary tool call with missing required fields
- **WHEN** the voice session emits `save_unknown_vocabulary` with a blank `term` or invalid JSON
- **THEN** the system submits a `ToolCallResult` with `isError = true` describing the validation failure without crashing the session

### Requirement: Log vocabulary practice tool schema and handler
The system SHALL expose and handle `log_vocabulary_practice(term, contextNote)` by matching the term in the active target language, recording a timestamped practice event, and returning updated progress (`practiceCount/3` or `moved_to_maintenance`) to the model.

#### Scenario: Practicing a word before reaching 3 exposures
- **WHEN** the voice session invokes `log_vocabulary_practice` for a tracked word whose updated `practiceCount` is `2` in `ACTIVE_TARGETING`
- **THEN** the system records the practice event, emits a notification (e.g. `2/3`), and returns a `ToolCallResult` containing the updated status and `2/3` progress

#### Scenario: Practicing a word on its third exposure transitions to maintenance
- **WHEN** the voice session invokes `log_vocabulary_practice` for a word reaching `practiceCount = 3`
- **THEN** the system records the practice event, transitions the word to `MAINTENANCE`, emits a notification, and returns a `ToolCallResult` indicating `moved_to_maintenance`

#### Scenario: Practicing an untracked term
- **WHEN** the voice session invokes `log_vocabulary_practice` for a term not found in the active target language vocabulary
- **THEN** the system returns a `ToolCallResult` with `isError = true` explaining the term was not found

### Requirement: Report minor issue tool schema and handler
The system SHALL expose and handle `report_minor_issue(userUtterance, correctedUtterance, explanationInUserLanguage, category)` by appending a `MinorIssueFeedback` item to the session UI state and immediately returning an `ok` tool result so the model continues speaking smoothly.

#### Scenario: Model silently reports a minor grammar slip
- **WHEN** the voice session invokes `report_minor_issue` with `userUtterance`, `correctedUtterance`, `explanationInUserLanguage`, and `category`
- **THEN** the system appends a `MinorIssueFeedback` entry to `TutorSessionUiState` and submits an immediate non-error `ToolCallResult` with `{"status":"ok"}`

#### Scenario: Unrecognized tool name is handled gracefully
- **WHEN** the voice session invokes an unknown tool name
- **THEN** the system submits a `ToolCallResult` with `isError = true` indicating the tool is unsupported

### Requirement: Optional additional system prompt at session start
When a live session starts, the system SHALL read `useAdditionalSystemPrompt` and the current saved Additional System Prompt. Only when `useAdditionalSystemPrompt` is enabled and the saved prompt is non-blank, the system SHALL append it immediately after the complete generated base prompt in the same system instructions. It SHALL append nothing when `useAdditionalSystemPrompt` is disabled or for empty or whitespace-only values.

#### Scenario: Default or custom instructions follow the generated prompt
- **WHEN** a live session starts with `useAdditionalSystemPrompt` enabled and a saved non-blank custom text
- **THEN** the system instructions start with the complete generated base prompt and end with the additional text, separated by a blank line

#### Scenario: Disabled additional prompt toggle omits additional instructions
- **WHEN** a live session starts with `useAdditionalSystemPrompt` disabled even though a non-blank additional prompt is saved
- **THEN** the system omits the additional system prompt from the generated instructions

#### Scenario: Blank additional instructions leave the base prompt identical
- **WHEN** the additional prompt is empty or contains only whitespace
- **THEN** the session receives exactly the generated base prompt, with no additional separator, heading, or whitespace

#### Scenario: Saved edits take effect on the next session
- **WHEN** the additional prompt is changed after a live session starts
- **THEN** the active session keeps its original instructions and the next live session uses the newly saved value

### Requirement: Previous session summary injection in system prompt
When a previous session summary is selected for a live session, the system SHALL append it after the generated base prompt and any included additional system prompt, introduced by the leading sentence `"In the last session, the following was discussed:"`.

#### Scenario: Previous session summary follows base and additional prompt
- **WHEN** instructions are built with `useAdditionalSystemPrompt` enabled, a non-blank additional prompt, and a non-blank previous session summary
- **THEN** the instructions contain the base prompt, followed by the additional prompt, followed by `"In the last session, the following was discussed:"` and the previous session summary

#### Scenario: Previous session summary without additional prompt follows base prompt
- **WHEN** instructions are built with `useAdditionalSystemPrompt` disabled (or blank additional prompt) and a non-blank previous session summary
- **THEN** the instructions contain the base prompt followed directly by `"In the last session, the following was discussed:"` and the previous session summary
