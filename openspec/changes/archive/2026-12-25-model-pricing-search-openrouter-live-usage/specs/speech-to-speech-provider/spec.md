# Spec Delta

## ADDED Requirements

### Requirement: Vendor-agnostic usage reporting events on voice sessions
`VoiceSessionEvent` SHALL include a vendor-agnostic usage event carrying reported text/audio input and output token counts and optional provider-reported USD cost so `RealtimeVoiceSession` implementations surface turn-level usage from `response.done` or equivalent server events without exposing vendor payload schemas.

#### Scenario: Realtime response completion emits usage metrics
- **WHEN** the underlying realtime provider emits a completed response containing token usage metadata
- **THEN** `RealtimeVoiceSession` emits a usage event with the reported input, output, and audio token counts (and optional USD cost)

#### Scenario: Provider response without usage metadata does not emit invalid usage
- **WHEN** the underlying realtime provider completes a response without a `usage` object
- **THEN** the session continues normally without emitting a zero or fabricated usage event
