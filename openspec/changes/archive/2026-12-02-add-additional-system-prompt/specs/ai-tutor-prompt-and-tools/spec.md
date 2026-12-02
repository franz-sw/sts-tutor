# Spec Delta

## ADDED Requirements

### Requirement: Optional additional system prompt at session start
When a live session starts, the system SHALL read the current saved Additional System Prompt and append it, if non-blank, immediately after the complete generated base prompt in the same system instructions. It SHALL append nothing for empty or whitespace-only values.

#### Scenario: Default or custom instructions follow the generated prompt
- **WHEN** a live session starts with the built-in default or saved non-blank custom text
- **THEN** the system instructions start with the complete generated base prompt and end with the additional text, separated by a blank line

#### Scenario: Blank additional instructions leave the base prompt identical
- **WHEN** the additional prompt is empty or contains only whitespace
- **THEN** the session receives exactly the generated base prompt, with no additional separator, heading, or whitespace

#### Scenario: Saved edits take effect on the next session
- **WHEN** the additional prompt is changed after a live session starts
- **THEN** the active session keeps its original instructions and the next live session uses the newly saved value
