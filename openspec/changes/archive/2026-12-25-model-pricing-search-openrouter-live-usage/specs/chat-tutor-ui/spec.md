# Spec Delta

## ADDED Requirements

### Requirement: Live Chat session and daily usage header chip
During an active Chat conversation, the Chat screen SHALL display a compact usage chip in the conversation header showing accumulated tokens/units and USD cost for the active session (and today's total), updating live as each turn completes.

#### Scenario: Header usage chip updates after a Chat turn
- **WHEN** a user submits a Chat turn and the STT, Agent, and TTS steps complete
- **THEN** the Chat conversation header chip updates immediately with the added tokens/units and USD cost

### Requirement: Per-reply STT, Agent, and TTS usage breakdown
Each assistant reply in an active Chat session SHALL display a subtle usage and cost caption showing the combined turn cost and per-step breakdown (STT when applicable, Agent tokens, and TTS characters).

#### Scenario: Assistant reply displays per-turn usage caption
- **WHEN** an assistant reply is appended after a voice turn
- **THEN** the assistant bubble displays a compact caption with the turn's USD cost and STT/Agent/TTS usage breakdown
