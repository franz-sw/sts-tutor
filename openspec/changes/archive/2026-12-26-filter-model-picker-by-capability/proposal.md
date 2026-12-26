# Proposal

## Why

Settings → Setup model pickers currently merge unfiltered remote provider model lists into every picker, so incompatible models are offered and selectable — e.g. normal text LLMs, embeddings, Whisper/TTS models appear as speech-to-speech (STS) voice models and fail when a session starts. The bundled per-provider lists are already correct; the leak is the remote search path in the model catalog, which must only surface models actually supported for the picker's task (role).

## What Changes

- **VOICE (speech-to-speech) picker becomes allowlist-only:** only the selected provider's built-in realtime models (e.g. `grok-voice-*`, `gpt-realtime-*`, OpenRouter `openai/gpt-realtime-*` / `x-ai/grok-voice`) plus user-added custom voice models are offered. Remote catalog data may enrich pricing/reasoning metadata for those models but never adds new voice models. **BREAKING:** previously saved voice selections that are not supported realtime models reset to the provider default on load.
- **Chat STT picker:** only dedicated transcription models (`output_modalities=transcription`) are offered, instead of the unfiltered catalog.
- **Chat TTS picker:** only dedicated speech/TTS models (`output_modalities=speech`) are offered, instead of generic `audio` models (chat-completions audio and music models).
- **Summarization and Chat Agent pickers:** remote results are restricted to text chat models serving the chat-completions endpoint (`output_modalities=text` + chat-completions endpoint on OpenRouter; non-chat model ids excluded for direct OpenAI/xAI), so embeddings/rerank/image/audio models disappear while legitimate text LLMs remain discoverable.
- **Cached catalog fallback applies the same per-role filtering** as the live fetch; cache entries without capability metadata are not offered for the strict (voice/STT/TTS) roles.
- **Selection validation:** model pickers reject selections outside the role's allowed set (built-in ∪ filtered search ∪ custom models for that role) instead of persisting any id; custom models remain the explicit per-role escape hatch.

## Capabilities

### New Capabilities

<!-- None: picker/search behavior is already owned by the two capabilities below. -->

### Modified Capabilities

- `tutor-settings`: Model pickers in Setup SHALL offer only models supported for the picker's role (voice = provider's built-in realtime models and custom voice models; summarization/chat agent = text models; STT = transcription models; TTS = speech models), SHALL reject unsupported selections, and SHALL reset a persisted unsupported selection to the provider/role default.
- `model-catalog-and-pricing`: Provider model search SHALL filter results by the requested role's capability (realtime allowlist for voice; `transcription` modality for STT; `speech` modality for TTS; text chat-completions models for summarization/chat agent), applying the same filter to the cached-catalog fallback and to direct OpenAI/xAI `/v1/models` results.

## Impact

- `shared/src/core/di/RegistryProviderCatalog.kt` — `searchModels` role handling and OpenAI/xAI remote filtering (main change).
- `shared/src/core/pricing/OpenRouterModelCatalogClient.kt` — catalog entries gain input/output modality and endpoint metadata; cached search becomes role-aware.
- `shared/src/settings/presentation/SettingsViewModel.kt` — membership validation in the `Select*Model` handlers; load-time fallback reuses the filtered lists.
- No UI structure changes in `SettingsSetupScreen.kt`; pickers render whatever the catalog returns.
- Tests: `RegistryProviderCatalogTest`, `SettingsViewModelTest` gain mixed-payload/filtering cases; the existing expectation that VOICE search returns `gpt-4o-realtime-preview` stays valid, while text/embedding/TTS ids in the same payload must be excluded.
