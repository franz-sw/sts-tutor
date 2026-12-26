# Spec Delta

## ADDED Requirements

### Requirement: Configurable reasoning effort for Chat Agent turns
The Chat pipeline SHALL pass the configured Chat agent reasoning effort to the agent turn generation. The agent provider SHALL send it using the selected provider's wire format (OpenAI and xAI Chat Completions: `reasoning_effort`; OpenRouter Chat Completions: `reasoning: {effort}`) only when the effort is explicit (`Auto` omits it) and supported by the selected provider and model; unsupported combinations SHALL be omitted client-side rather than sent. When an explicit effort is sent, the request SHALL omit the sampling temperature; with `Auto`, today's temperature behavior SHALL be unchanged.

#### Scenario: Explicit effort is sent to OpenAI
- **WHEN** `chatAgentProviderId` is `openai_realtime`, `chatAgentModelName` supports `Low`, the configured Chat agent effort is `Low`, and the user sends a Chat turn
- **THEN** the Chat Completions request contains `reasoning_effort` set to `"low"` and does not contain `temperature`

#### Scenario: Auto preserves current request shape
- **WHEN** the configured Chat agent effort is `Auto` and the user sends a Chat turn
- **THEN** the Chat Completions request contains no reasoning field and keeps the existing sampling temperature

#### Scenario: Unsupported effort is omitted instead of rejected
- **WHEN** `chatAgentProviderId` is `grok_voice`, `chatAgentModelName` is `grok-4.20-non-reasoning`, and the configured Chat agent effort is `High`
- **THEN** the Chat Completions request contains no `reasoning_effort` field and the turn proceeds with the model's fixed behavior
