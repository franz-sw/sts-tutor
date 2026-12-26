# session-summarization Specification

## Purpose

Captures live tutoring conversation transcripts, generates target-language session topics and summaries using a configured text LLM from the active provider, and persists the last 50 summarized sessions for future context continuity.

## Requirements

### Requirement: Target-language session summarization via provider text model
The system SHALL generate a concise session `topic` and `summary` in the active `targetLanguage` from the captured session transcript using the configured summarization text model and API key for the active provider.

#### Scenario: Successful summarization produces topic and summary in target language
- **WHEN** the user requests summarization for a completed session with captured transcript turns and valid provider credentials
- **THEN** the system sends the transcript to the active provider's text completion endpoint using the configured summarization model and returns a non-blank `topic` and `summary` in `targetLanguage`

#### Scenario: Summarization failure surfaces an error without saving
- **WHEN** the text completion request fails due to network, authentication, or malformed response errors
- **THEN** the system does not persist a summary record and surfaces an error message to the caller

#### Scenario: Missing transcript turns cannot be summarized
- **WHEN** no transcript turns were captured during the session
- **THEN** summarization is not permitted or reports a clear diagnostic error without calling the provider

### Requirement: Retain last 50 summarized sessions in local database
The system SHALL persist each generated session summary (including `id`, `targetLanguage`, `topic`, `summary`, and `createdAtEpochMs`) in local Room storage and SHALL retain at most the 50 most recent summarized sessions across all languages.

#### Scenario: Saving a 51st summary prunes the oldest entry
- **WHEN** 50 summarized sessions already exist in the database and a new summary is saved
- **THEN** the newly saved summary is persisted and the oldest summary by creation timestamp is deleted so total stored count remains 50

#### Scenario: Querying saved summaries filters by target language newest-first
- **WHEN** saved summaries exist for multiple target languages and the caller queries summaries for `hu`
- **THEN** the system returns only summaries where `targetLanguage` matches `hu`, ordered newest-first

### Requirement: Single and target-language bulk deletion of saved session summaries
The session summary repository SHALL support deleting a single saved summary by `id` and deleting all saved summaries for a given `targetLanguage`.

#### Scenario: Deleting a summary by ID removes only that summary
- **WHEN** two summaries exist for `de` and deletion is invoked for one summary's `id`
- **THEN** only the targeted summary is removed and the other remains persisted

#### Scenario: Deleting all summaries for a target language preserves other languages
- **WHEN** summaries exist for `de` and `es` and bulk deletion is invoked for `de`
- **THEN** all `de` summaries are removed while `es` summaries remain intact

### Requirement: Summarization usage and cost capture
The session summarizer SHALL parse token usage (and optional provider-reported USD cost) from the text completion response and record it under the `SUMMARIZATION` usage category, returning the summary's usage metrics for immediate UI display.

#### Scenario: Successful summarization returns and persists token and cost metrics
- **WHEN** a session summary request succeeds and the provider returns prompt and completion token counts
- **THEN** the summarizer computes or uses the reported USD cost, persists the usage under `(SUMMARIZATION, modelName)`, and includes the token and cost metrics in the returned result

#### Scenario: Failed summarization records no usage
- **WHEN** the summarization request fails before receiving a completion response
- **THEN** no `SUMMARIZATION` usage is recorded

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
