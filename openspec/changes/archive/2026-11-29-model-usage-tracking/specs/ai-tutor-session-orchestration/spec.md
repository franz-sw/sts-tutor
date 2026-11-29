## ADDED Requirements

### Requirement: Session duration logging per active model
When a connected voice session ends via explicit stop, provider disconnect, or non-recoverable error, the session controller SHALL record the elapsed connected duration in whole seconds for the model configured at session start.

#### Scenario: Connected session logs elapsed seconds once on stop
- **WHEN** a session using `grok-voice-3.0` transitions to connected and is stopped 45 seconds later
- **THEN** `TutorUsagePort.addUsage("grok-voice-3.0", 45)` is invoked exactly once

#### Scenario: Failed connection before Connected does not log usage
- **WHEN** `start()` fails before `VoiceSessionEvent.Connected` is received
- **THEN** no usage duration is recorded
