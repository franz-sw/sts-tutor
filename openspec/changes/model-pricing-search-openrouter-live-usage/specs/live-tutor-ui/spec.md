# Spec Delta

## MODIFIED Requirements

### Requirement: Bottom-right daily usage chip
The Live Tutor screen SHALL display a compact chip in the bottom-right corner showing today's logged usage (duration, tokens, and USD cost) for the currently selected model, and updating live during an active session as turns complete.

#### Scenario: Chip reflects active model daily usage
- **WHEN** the user views the Live Tutor screen with model `grok-voice-3.0` selected and `125` seconds and `$0.0500` logged today
- **THEN** the bottom-right chip displays today's formatted usage (`2m 05s` and `$0.0500`) for `grok-voice-3.0`

#### Scenario: Chip updates live during an active voice session
- **WHEN** a live voice session is active and a response completes with reported token usage or elapsed duration
- **THEN** the usage chip updates live to reflect the current session's accumulated tokens/duration and USD cost

## ADDED Requirements

### Requirement: Live Summary usage and cost display
When a Live Tutor session summary is generated, the Live Tutor screen SHALL display a compact usage and cost indicator (tokens and USD cost) for that summarization call.

#### Scenario: Completed summarization displays tokens and cost
- **WHEN** the user taps "Summarize Session" and summarization succeeds with `1,240` tokens and `$0.0021` cost
- **THEN** the Live Tutor screen displays the summary confirmation along with the formatted token count and USD cost
