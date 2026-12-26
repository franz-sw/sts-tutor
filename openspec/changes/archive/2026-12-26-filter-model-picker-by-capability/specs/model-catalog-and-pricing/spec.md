# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

### Requirement: Cached catalog fallback applies the same role filtering
When the live catalog fetch fails or is unavailable, searching the locally cached OpenRouter catalog SHALL apply the same per-role capability filter as the live search. Cached entries without modality/endpoint metadata SHALL NOT be offered for the strict voice, STT, or TTS roles.

#### Scenario: Offline search does not surface incompatible cached models
- **WHEN** the live OpenRouter catalog fetch fails and the user searches the voice, STT, or TTS picker
- **THEN** only cached models proven supported for that role (plus built-in and custom models) are displayed, and incompatible cached models such as text LLMs are excluded
