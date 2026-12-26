# Spec Delta

## ADDED Requirements

### Requirement: Configurable reasoning effort in Grok session setup
The Grok Voice session SHALL map the configured vendor-agnostic reasoning effort onto Grok Voice's binary `reasoning.effort` scale in the `session.update` payload: `None` SHALL be sent as `"none"`, any other explicit effort (`Minimal`, `Low`, `Medium`, `High`, `XHigh`) SHALL be sent as `"high"`, and `Auto` SHALL omit the field entirely so the server default (`"high"`) applies.

#### Scenario: Auto sends no reasoning field
- **WHEN** `connect()` is invoked with `reasoningEffort = Auto`
- **THEN** the `session.update` payload contains no `reasoning` field and the session otherwise connects as today

#### Scenario: Explicit effort above None enables high reasoning
- **WHEN** `connect()` is invoked with `reasoningEffort = Medium` (or `Low`, `Minimal`, `High`, or `XHigh`)
- **THEN** the `session.update` payload contains `reasoning.effort` set to `"high"`

#### Scenario: None disables reasoning
- **WHEN** `connect()` is invoked with `reasoningEffort = None`
- **THEN** the `session.update` payload contains `reasoning.effort` set to `"none"`
