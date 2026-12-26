# Spec Delta

## ADDED Requirements

### Requirement: Configurable reasoning effort in OpenAI Realtime session setup
The OpenAI Realtime session SHALL map the configured vendor-agnostic reasoning effort onto `session.reasoning.effort` in the `session.update` payload: `Minimal`, `Low`, `Medium`, `High`, and `XHigh` SHALL be sent as the matching lowercase values; `None` SHALL be omitted because OpenAI Realtime reasoning models do not accept a reasoning-off value; and `Auto` SHALL omit the field entirely so the server default (`"low"`) applies.

#### Scenario: Auto sends no reasoning field
- **WHEN** `connect()` is invoked with `reasoningEffort = Auto`
- **THEN** the `session.update` payload contains no `reasoning` field and the session otherwise connects as today

#### Scenario: Explicit effort is sent to the session
- **WHEN** `connect()` is invoked with `reasoningEffort = High`
- **THEN** the `session.update` payload contains `reasoning.effort` set to `"high"`

#### Scenario: None is omitted instead of sent
- **WHEN** `connect()` is invoked with `reasoningEffort = None`
- **THEN** the `session.update` payload contains no `reasoning` field, so the session follows the server default rather than being rejected
