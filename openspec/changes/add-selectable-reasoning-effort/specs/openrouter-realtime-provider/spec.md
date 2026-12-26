# Spec Delta

## ADDED Requirements

### Requirement: Configurable reasoning effort in OpenRouter Realtime session setup
The OpenRouter Realtime session SHALL map the configured vendor-agnostic reasoning effort onto `session.reasoning.effort` in the `session.update` payload using OpenRouter realtime's scale: `Low` SHALL be sent as `"low"`, `Medium` as `"medium"`, and `High`/`XHigh` as `"high"`; `Minimal` and `None` SHALL be clamped to `"low"` or omitted (OpenRouter realtime rejects `"minimal"`); and `Auto` SHALL omit the field entirely so the server default applies. Values outside the OpenRouter realtime scale SHALL never be sent verbatim.

#### Scenario: Auto sends no reasoning field
- **WHEN** a Live Tutor session connects via OpenRouter with `reasoningEffort = Auto`
- **THEN** the `session.update` payload contains no `reasoning` field and the session otherwise connects as today

#### Scenario: Explicit effort is sent on the OpenRouter scale
- **WHEN** a Live Tutor session connects via OpenRouter with `reasoningEffort = XHigh`
- **THEN** the `session.update` payload contains `reasoning.effort` set to `"high"`

#### Scenario: Off-scale efforts are never sent verbatim
- **WHEN** a Live Tutor session connects via OpenRouter with `reasoningEffort = Minimal` or `None`
- **THEN** the `session.update` payload does not contain `"minimal"` or `"none"` as the effort value
