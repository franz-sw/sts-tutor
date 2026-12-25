# Spec Delta

## ADDED Requirements

### Requirement: Summarization usage and cost capture
The session summarizer SHALL parse token usage (and optional provider-reported USD cost) from the text completion response and record it under the `SUMMARIZATION` usage category, returning the summary's usage metrics for immediate UI display.

#### Scenario: Successful summarization returns and persists token and cost metrics
- **WHEN** a session summary request succeeds and the provider returns prompt and completion token counts
- **THEN** the summarizer computes or uses the reported USD cost, persists the usage under `(SUMMARIZATION, modelName)`, and includes the token and cost metrics in the returned result

#### Scenario: Failed summarization records no usage
- **WHEN** the summarization request fails before receiving a completion response
- **THEN** no `SUMMARIZATION` usage is recorded
