# Spec Delta

## ADDED Requirements

### Requirement: Vendor-agnostic transcript events on voice sessions
`VoiceSessionEvent` SHALL include a vendor-agnostic transcript event carrying the speaker role (`User` or `Assistant`) and the transcribed text so `RealtimeVoiceSession` implementations emit completed user and assistant utterances without exposing provider-specific payload schemas.

#### Scenario: User speech transcript is emitted
- **WHEN** the underlying realtime provider completes transcription of a user utterance
- **THEN** the `RealtimeVoiceSession` emits a transcript event with role `User` and the transcribed text

#### Scenario: Assistant speech transcript is emitted
- **WHEN** the underlying realtime provider completes the transcript of an assistant response
- **THEN** the `RealtimeVoiceSession` emits a transcript event with role `Assistant` and the transcribed text
