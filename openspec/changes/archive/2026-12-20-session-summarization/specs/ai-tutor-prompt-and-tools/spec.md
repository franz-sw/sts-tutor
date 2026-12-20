# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

### Requirement: Previous session summary injection in system prompt
When a previous session summary is selected for a live session, the system SHALL append it after the generated base prompt and any included additional system prompt, introduced by the leading sentence `"In the last session, the following was discussed:"`.

#### Scenario: Previous session summary follows base and additional prompt
- **WHEN** instructions are built with `useAdditionalSystemPrompt` enabled, a non-blank additional prompt, and a non-blank previous session summary
- **THEN** the instructions contain the base prompt, followed by the additional prompt, followed by `"In the last session, the following was discussed:"` and the previous session summary

#### Scenario: Previous session summary without additional prompt follows base prompt
- **WHEN** instructions are built with `useAdditionalSystemPrompt` disabled (or blank additional prompt) and a non-blank previous session summary
- **THEN** the instructions contain the base prompt followed directly by `"In the last session, the following was discussed:"` and the previous session summary
