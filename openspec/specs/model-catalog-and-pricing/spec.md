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
The system SHALL allow searching models by query string for the active provider in model pickers, filtered by the requested role's capability — only the provider's supported realtime models for voice, only transcription models for Chat STT, only speech/TTS models for Chat TTS, and only text chat-completions models for summarization and chat agent — querying OpenRouter `/api/v1/models` with the role's modality/endpoint filters or OpenAI/xAI `/v1/models` when an API key is configured, and falling back gracefully to filtering local entries when offline or unkeyed.

#### Scenario: Searching OpenRouter models by name or slug
- **WHEN** the user types a search query in a text model picker (summarization or chat agent) for `openrouter`
- **THEN** matching text chat models from the OpenRouter catalog are displayed with their pricing and can be selected, while non-text models are excluded

#### Scenario: Searching OpenAI or xAI models with an API key
- **WHEN** the user triggers a provider model search for `openai_realtime` or `grok_voice` with a configured API key
- **THEN** the system queries that provider's `/v1/models` endpoint, filters the returned model IDs by the query, and additionally excludes every model that is not supported for the requested role (for voice, only realtime models are returned even when the account also lists text, embedding, STT, or TTS models)

#### Scenario: Voice search on OpenRouter returns only realtime models
- **WHEN** the user searches the voice model picker for the `openrouter` provider
- **THEN** only realtime speech-to-speech models supported by OpenRouter are displayed; chat-completions audio models (e.g. `openai/gpt-audio`), music-generation models, TTS models, STT models, and text LLMs are excluded

#### Scenario: STT and TTS searches return only their dedicated modalities
- **WHEN** the user searches the Chat STT picker or the Chat TTS picker for `openrouter`
- **THEN** only dedicated transcription models (STT) or dedicated speech/TTS models (TTS) are displayed, respectively, each usable with its `/api/v1/audio/transcriptions` or `/api/v1/audio/speech` endpoint

### Requirement: Cached catalog fallback applies the same role filtering
When the live catalog fetch fails or is unavailable, searching the locally cached OpenRouter catalog SHALL apply the same per-role capability filter as the live search. Cached entries without modality/endpoint metadata SHALL NOT be offered for the strict voice, STT, or TTS roles.

#### Scenario: Offline search does not surface incompatible cached models
- **WHEN** the live OpenRouter catalog fetch fails and the user searches the voice, STT, or TTS picker
- **THEN** only cached models proven supported for that role (plus built-in and custom models) are displayed, and incompatible cached models such as text LLMs are excluded

### Requirement: Persistent custom model definitions with optional rates
The system SHALL allow users to add, select, and delete custom model entries scoped to a provider and model role (voice, summarization, STT, TTS, or chat agent), with optional user-entered pricing rates, persisted across app restarts.

#### Scenario: Adding and selecting a custom model with rates
- **WHEN** the user adds a custom model ID with input and output per-1M-token USD rates for a provider
- **THEN** the custom model is persisted, appears in that provider's model picker with its configured cost, and can be selected

#### Scenario: Deleting a custom model
- **WHEN** the user deletes a previously saved custom model that is not currently active (or deletes it and falls back)
- **THEN** the custom model is removed from storage and no longer appears in the picker

### Requirement: Reasoning support metadata in catalog entries
Every model entry exposed by the catalog SHALL carry optional reasoning-support metadata describing the reasoning efforts the model accepts for its role (an empty/absent set means reasoning effort is unsupported), following the same hybrid resolution as pricing: a bundled capability table for built-in xAI and OpenAI models, OpenRouter's per-model `reasoning.supported_efforts` metadata for catalog models, and unsupported for custom models without known support.

#### Scenario: Built-in non-reasoning model reports unsupported
- **WHEN** the catalog lists `grok-4.20-non-reasoning` as a summarization or Chat agent model for `grok_voice`
- **THEN** its reasoning-support metadata is empty/absent, so the corresponding reasoning-effort picker row is disabled and displays "Unsupported"

#### Scenario: Built-in reasoning model reports its supported efforts
- **WHEN** the catalog lists `grok-4.7` or an OpenAI text model such as `gpt-5.4` for a text role
- **THEN** its reasoning-support metadata lists exactly the efforts that model accepts (for example `low`, `medium`, `high`, `xhigh` for `gpt-5.4`, excluding `minimal` and including `none` only where the model accepts it)

#### Scenario: OpenRouter searched model exposes gateway effort metadata
- **WHEN** the user searches OpenRouter models in a picker and a returned model includes `reasoning.supported_efforts`
- **THEN** the catalog entry carries those supported efforts (and the model's mandatory-reasoning flag when present), and `none` is not offered when reasoning is mandatory

#### Scenario: Cached reasoning metadata survives offline restart
- **WHEN** OpenRouter catalog metadata including reasoning support was previously fetched and the app restarts without network connectivity
- **THEN** the catalog serves the locally cached reasoning-support metadata together with the cached pricing until refreshed
