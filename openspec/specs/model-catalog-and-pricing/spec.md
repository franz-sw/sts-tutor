# model-catalog-and-pricing Specification

## Purpose

Provides a unified, provider-aware model catalog with hybrid pricing resolution (live OpenRouter catalog pricing, bundled xAI/OpenAI rates, and custom model rates), provider model search, and persistent custom model definitions.

## Requirements

### Requirement: Model pricing metadata in catalog entries
Every model entry exposed by the catalog SHALL carry optional pricing metadata covering text input/output per-token rates, audio input/output per-token rates, per-minute session rates, per-character synthesis rates, or per-request rates, formatted for display in USD.

#### Scenario: OpenRouter model displays fetched pricing
- **WHEN** the catalog contains an OpenRouter model with fetched prompt and completion token prices
- **THEN** the model entry exposes formatted USD pricing alongside its display name

#### Scenario: Built-in xAI and OpenAI models display bundled pricing
- **WHEN** the catalog lists built-in models for `grok_voice` or `openai_realtime`
- **THEN** each built-in model exposes its bundled default USD rate metadata

#### Scenario: Unpriced custom model indicates unknown cost
- **WHEN** a user adds a custom model without entering pricing rates
- **THEN** the model entry displays an unpriced indicator without blocking selection

### Requirement: Hybrid pricing resolution and local caching
The system SHALL fetch and cache model pricing from OpenRouter's `/api/v1/models` endpoint locally, use a bundled default rate table for built-in xAI and OpenAI models, and apply user-configured rates for custom models when computing session or turn costs.

#### Scenario: Cached OpenRouter pricing survives offline restart
- **WHEN** OpenRouter pricing was previously fetched and the app restarts without network connectivity
- **THEN** the catalog serves the locally cached OpenRouter models and pricing until refreshed

#### Scenario: Provider-reported cost takes precedence when available
- **WHEN** an AI response includes an explicit USD cost field alongside token usage
- **THEN** the cost calculator uses the provider-reported cost instead of recomputing from cached rates

### Requirement: Provider model search across model pickers
The system SHALL allow searching models by query string for the active provider in model pickers, querying OpenRouter `/api/v1/models` (filtered by relevant modality) or OpenAI/xAI `/v1/models` when an API key is configured, and falling back gracefully to filtering local entries when offline or unkeyed.

#### Scenario: Searching OpenRouter models by name or slug
- **WHEN** the user types a search query in a model picker for `openrouter`
- **THEN** matching models from the OpenRouter catalog are displayed with their pricing and can be selected

#### Scenario: Searching OpenAI or xAI models with an API key
- **WHEN** the user triggers a provider model search for `openai_realtime` or `grok_voice` with a configured API key
- **THEN** the system queries that provider's `/v1/models` endpoint and filters the returned model IDs by the query

### Requirement: Persistent custom model definitions with optional rates
The system SHALL allow users to add, select, and delete custom model entries scoped to a provider and model role (voice, summarization, STT, TTS, or chat agent), with optional user-entered pricing rates, persisted across app restarts.

#### Scenario: Adding and selecting a custom model with rates
- **WHEN** the user adds a custom model ID with input and output per-1M-token USD rates for a provider
- **THEN** the custom model is persisted, appears in that provider's model picker with its configured cost, and can be selected

#### Scenario: Deleting a custom model
- **WHEN** the user deletes a previously saved custom model that is not currently active (or deletes it and falls back)
- **THEN** the custom model is removed from storage and no longer appears in the picker
