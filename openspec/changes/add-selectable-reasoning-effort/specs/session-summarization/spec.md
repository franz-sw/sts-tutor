# Spec Delta

## ADDED Requirements

### Requirement: Configurable reasoning effort for summarization
The session summarizer SHALL accept the configured summarization reasoning effort and send it using the active provider's wire format (OpenAI and xAI Chat Completions: `reasoning_effort`; OpenRouter Chat Completions: `reasoning: {effort}`) only when the effort is explicit (`Auto` omits it) and supported by the active provider and summarization model; unsupported combinations SHALL be omitted client-side rather than sent. When an explicit effort is sent, the request SHALL omit the sampling temperature; with `Auto`, today's temperature behavior SHALL be unchanged. Usage and cost capture SHALL continue to record the completion's reported token usage regardless of the effort sent.

#### Scenario: Explicit effort is sent with summarization
- **WHEN** the active provider is `openai_realtime`, the summarization model supports `Low`, the configured summarization effort is `Low`, and the user ends a Live Tutor session
- **THEN** the summarization Chat Completions request contains `reasoning_effort` set to `"low"` and does not contain `temperature`

#### Scenario: Auto preserves current summarization behavior
- **WHEN** the configured summarization effort is `Auto` and the user ends a Live Tutor session
- **THEN** the summarization request contains no reasoning field and keeps the existing sampling temperature

#### Scenario: Unsupported summarization effort is omitted
- **WHEN** the active provider is `grok_voice`, the summarization model is `grok-4.20-non-reasoning`, and the configured summarization effort is `High`
- **THEN** the summarization request contains no `reasoning_effort` field and the summary is still generated and saved
