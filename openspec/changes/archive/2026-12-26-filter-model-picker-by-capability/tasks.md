# Tasks

## 1. OpenRouter capability metadata and role-aware cache search

- [x] 1.1 Extend `OpenRouterCatalogEntry` and its DTO in `OpenRouterModelCatalogClient` with `architecture.input_modalities`, `architecture.output_modalities`, and `endpoints`, parsed in `parseModelsJson` and persisted through the cache upsert; verify with a unit test parsing a sample catalog payload containing those fields
- [x] 1.2 Make `searchCached` apply a per-role capability predicate (voice/STT/TTS/text) instead of name-only filtering, excluding entries without modality/endpoint metadata for the strict roles; verify with unit tests covering each role against a mixed cached set

## 2. Role filtering in `RegistryProviderCatalog.searchModels`

- [x] 2.1 VOICE allowlist: restrict voice results to the provider's `supportedModels` plus query filtering, let remote entries only enrich pricing/reasoning for allowlisted ids, and skip the direct OpenAI/xAI remote fetch for VOICE; verify with a unit test where a mixed `/v1/models` payload (`gpt-4o`, `whisper-1`, `tts-1`, `text-embedding-*`, `gpt-realtime-2.1`) yields only realtime models
- [x] 2.2 OpenRouter role mapping: query `output_modalities=transcription` for CHAT_STT, `speech` for CHAT_TTS (replacing `null`/`audio`), and `text` plus `endpoints=/api/v1/chat/completions` for SUMMARIZATION/CHAT_AGENT, applying the same predicate to the cached fallback; verify with MockEngine unit tests asserting the request query parameters and per-role results from a mixed payload (`gpt-audio`, music model, text LLM, ElevenLabs TTS, STT model)
- [x] 2.3 Direct-provider text-role filtering: exclude non-chat ids (`*realtime*`, `grok-voice*`, `text-embedding*`, `whisper*`, `tts-*`, image models) from OpenAI/xAI remote results for SUMMARIZATION/CHAT_AGENT on top of the curated summarization lists; verify with a unit test feeding a mixed payload and asserting only text chat models remain
- [x] 2.4 Resolve the design's TTS open question: check whether non-ElevenLabs speech models tolerate the hardcoded `provider.options.elevenlabs` in `OpenRouterTtsProvider`; if not, restrict TTS results to ElevenLabs speech models, otherwise keep the full `speech` set — verify with a unit test asserting the resulting TTS model set

## 3. Selection validation and persisted-value repair in Settings

- [x] 3.1 Add membership validation to all `Select*Model` handlers in `SettingsViewModel`: reject ids outside the role's allowed set (available built-in list ∪ filtered search results ∪ custom models for that role/provider) with `validationError`, retaining the previous model and not persisting; verify with `SettingsViewModelTest` cases for a text LLM rejected as voice model and an LLM rejected as STT/TTS model
- [x] 3.2 Confirm the load-time fallback resets a persisted unsupported voice model (e.g. a previously saved text LLM) to the provider default while a custom model for the role stays selected, adjusting only if the filtered lists require it; verify with `SettingsViewModelTest` cases for both the reset and the custom-model-kept scenarios

## 4. Integration verification

- [x] 4.1 Run the targeted unit tests (`RegistryProviderCatalogTest`, `SettingsViewModelTest`, catalog client tests) and then `.\kotlin.bat test` and `.\kotlin.bat check`; verify all pass with no boundary violations (no new cross-feature imports from `settings/`)

## Workflow follow-up

- Archive the change after the project's review requirements are satisfied.
- Verify the archived result.
