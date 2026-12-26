# Design

## Context

See proposal.md for motivation. Current state, verified in code:

- Built-in lists are already correct per role: `SpeechToSpeechProvider.supportedModels` (realtime only: `grok-voice-*`, `gpt-realtime-*`, OpenRouter `openai/gpt-realtime-*`/`x-ai/grok-voice`) and `supportedSummarizationModels` (text only) in `livetutor/data/`; OpenRouter STT/TTS lists in `RegistryProviderCatalog`.
- The leak is `RegistryProviderCatalog.searchModels` (`shared/src/core/di/RegistryProviderCatalog.kt:116-173`): OpenAI/xAI `/v1/models` results are merged unfiltered (`fetchOpenAiStyleModels`, lines 175-199); OpenRouter VOICE/TTS query `output_modalities=audio`; CHAT_STT queries with no modality. The cached fallback (`OpenRouterModelCatalogClient.searchCached`) filters by name only, and `OpenRouterCatalogEntry` stores no modality/endpoint metadata.
- OpenRouter's Models API distinguishes `audio` (chat-completions audio models such as `openai/gpt-audio`, music models) from `speech` (dedicated TTS serving `/api/v1/audio/speech`) and `transcription` (dedicated STT serving `/api/v1/audio/transcriptions`). Verified against the live catalog: `openai/gpt-realtime-2.1` appears with `text+audio` modalities and only chat-completions endpoints listed — there is no machine-readable "realtime" flag, and `gpt-audio`/`lyria-*` pass any modality test while not serving the realtime WebSocket endpoint the app connects to.
- OpenAI/xAI `GET /v1/models` returns only ids (+ owner/timestamps) — no capability metadata at all.
- `SettingsViewModel` `Select*Model` handlers only blank-check; the picker triggers a remote search on open, so remote junk is shown immediately. Load-time fallback already resets a saved model missing from the provider's available list.

## Goals / Non-Goals

**Goals:**
- Guarantee every model offered in a Setup picker can actually serve that role's endpoint for the selected provider.
- Keep legitimate remote discovery where it is safe (text roles on OpenRouter) and keep pricing/reasoning enrichment for built-in models.
- Apply identical filtering to live fetch, cached fallback, and direct-provider fetch — no path can reintroduce incompatible models.

**Non-Goals:**
- Removing or restricting user-added custom models (the deliberate per-role escape hatch).
- Filtering in the Compose UI layer.
- Adding new providers/models to the bundled lists (separate content update when vendors launch models).

## Decisions

**Filter at the catalog boundary, not in the UI.** `ProviderCatalog.searchModels` (and `localModelsFor`) is the single choke point all five pickers already consume via `SettingsViewModel.runModelSearch`. Alternatives: filtering by id substring in `SearchableModelPickerDialog` — rejected, duplicates logic per picker and cannot distinguish same-name models across providers/roles.

**VOICE: provider allowlist is the source of truth; remote data only enriches.** For `ModelRole.VOICE`, results are the provider's `supportedModels` (already exposed via `modelsForProvider`) plus query filtering; any remote entry whose id is in that allowlist may contribute pricing/reasoning metadata via the existing `mergeAndFilter`, but remote ids outside the allowlist are dropped. For direct `grok_voice`/`openai_realtime` the remote fetch becomes unnecessary for VOICE and is skipped. Alternative considered: modality filter (`output_modalities=audio` + `input_modalities=audio`) — rejected because `gpt-audio` and Lyria music models satisfy it yet cannot serve `wss://…/realtime?model=…`, and no catalog field marks realtime support. Trade-off: a newly launched realtime model appears only after its id is added to the provider's `SUPPORTED_MODELS` list (one-line content change; custom models remain the workaround).

**STT/TTS: dedicated modality params on OpenRouter.** Map `CHAT_STT → output_modalities=transcription` and `CHAT_TTS → output_modalities=speech` (replacing `null`/`audio`). `OpenRouterModelCatalogClient.fetchModels` already accepts `outputModalities`; the dedicated catalog endpoints (`/api/v1/audio/transcriptions/models`, `/api/v1/audio/speech/models`) were considered but rejected to keep one fetch/parse/cache path — the modality param yields the same model set for this use.

**Text roles: modality + endpoint filter on OpenRouter, id-pattern exclusion for direct providers.** Summarization/Chat Agent query `output_modalities=text` with `endpoints=/api/v1/chat/completions` (`fetchModels` already supports the `endpoints` param). For OpenAI/xAI, whose `/v1/models` has no metadata, remote ids are excluded by pattern (`*realtime*`, `grok-voice*`, `text-embedding*`, `whisper*`, `tts-*`, image-model prefixes) on top of the curated `supportedSummarizationModels`. Alternative considered: strict allowlist for text roles too — rejected because any chat-completions text model genuinely works for summarization/chat-agent (both call plain `chat/completions` with JSON-in-content parsing), and remote text discovery was the point of the earlier model-search change.

**Carry capability metadata through the cache.** Extend `OpenRouterCatalogEntry` and its DTO with `architecture.input_modalities`, `architecture.output_modalities`, and `endpoints`, parsed in `parseModelsJson` and persisted via the existing cache upsert. `searchCached` gains the same role predicate the live path uses; entries cached before this change lack the fields and are excluded for VOICE/STT/TTS (they are repopulated by the next successful fetch, and built-in lists cover those roles meanwhile).

**Defense in depth in `SettingsViewModel`.** Each `Select*Model` handler validates membership in the role's allowed set (available built-in list ∪ current filtered search results ∪ custom models for that role/provider) and shows `validationError` instead of persisting otherwise. This covers stale search results racing a provider switch. The existing load-time fallback (reset when the saved model is absent from the available list) then automatically repairs values persisted before this change, since the available lists are now filtered.

## Risks / Trade-offs

- [New realtime/STT/TTS models from vendors are invisible until bundled lists or modality results include them] → Accept for VOICE (safety over freshness; custom-model escape hatch exists); STT/TTS use live modality queries so new models appear automatically there.
- [Id-pattern exclusion for direct OpenAI/xAI text search misses a future non-chat model family] → Impact is a failed chat call, not a broken live session; VOICE (the fragile role) uses an allowlist, not patterns. Mitigated by mixed-payload unit tests.
- [OpenRouter changes modality param semantics] → Tests assert the exact query parameters sent (`output_modalities`, `endpoints`) via MockEngine, so a regression fails CI rather than reaching users.
- [TTS speech-modality results include non-ElevenLabs vendors while `OpenRouterTtsProvider` hardcodes `provider.options.elevenlabs`] → See Open Questions; worst case is a rejected-voice-option error for those models, contained to the TTS picker.

## Migration Plan

No schema or persistence migration: filtering is read-time. Previously persisted unsupported selections are repaired by the existing load-time fallback to the provider/role default once the filtered lists land. Rollback is a plain revert of the catalog/ViewModel filtering (no data to undo; custom models untouched).

## Open Questions

- Should TTS remote results be further restricted to ElevenLabs models given the hardcoded `provider.options.elevenlabs.language_code` in `OpenRouterTtsProvider`, or is passing those options to other speech vendors harmless? Decidable during implementation by checking OpenRouter's TTS provider-options behavior; either outcome still satisfies the spec (the speech-modality set is a superset).
