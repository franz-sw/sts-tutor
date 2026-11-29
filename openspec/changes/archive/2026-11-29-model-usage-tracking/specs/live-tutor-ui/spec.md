## ADDED Requirements

### Requirement: Bottom-right daily usage chip
The Live Tutor screen SHALL display a compact chip in the bottom-right corner showing today's logged usage duration for the currently selected model.

#### Scenario: Chip reflects active model daily usage
- **WHEN** the user views the Live Tutor screen with model `grok-voice-3.0` selected and `125` seconds logged today
- **THEN** the bottom-right chip displays today's formatted usage (`2m 05s`) for `grok-voice-3.0`
