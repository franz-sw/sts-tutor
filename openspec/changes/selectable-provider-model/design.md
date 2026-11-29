# Design

## Context

Settings today edits `providerId`/`modelName` as free text
(`SettingsScreen.kt:170-208`) with only non-blank validation, while
`ProviderRegistry.availableProviders()` / `SpeechToSpeechProvider`
(`shared/src/livetutor/domain/`) already list local implementations and
`GrokVoiceProvider` only exposes a single `DEFAULT_MODEL`. Settings
presentation may only depend on `settings/domain`, so it cannot import the
live-tutor registry directly. See `proposal.md` for motivation and the
delta specs in `specs/` for requirements.

## Goals / Non-Goals

**Goals:**

- Expose a vendor-agnostic supported-models list with a default on the
  `SpeechToSpeechProvider` contract, with Grok publishing
  `grok-voice-3.0` (default) and `grok-voice-latest`.
- Feed Settings a local-selection list without crossing the
  `settings` → `livetutor` feature boundary, and drive strictly-selectable
  provider/model controls whose selection persists via the existing
  `SettingsRepository`.

**Non-Goals:**

- Remote model fetching (`GET /v1/models`), caching, or refresh UI.
- New providers or changes to credentials, readiness computation, or
  session creation beyond the new list contract.

## Decisions

### Vendor-agnostic model option type

Add a `ModelOption(id, displayName)`-style value type in
`livetutor/domain` and `supportedModels: List<ModelOption>` plus
`defaultModelName: String` (default must be contained in the list) on
`SpeechToSpeechProvider`. *Why:* mirrors the established
`LanguageOption`/`LanguagePresets` pattern and keeps display names
presentation-ready without leaking vendor strings into Settings. Rejected:
bare `List<String>` (no display names). Update the test fake to expose a
deterministic list so registry/fake tests stay meaningful.

### Provider list reaches Settings through a settings-domain port

Define a small `ProviderCatalog` port in `settings/domain` (provider
options with `id`+`displayName`, plus per-provider model options) and have
the Settings ViewModel consume it alongside `SettingsRepository`. Wire the
implementation from `ProviderRegistry` in DI/composition so neither
`settings/presentation` nor `settings/domain` imports `livetutor`. *Why:*
preserves the AGENTS.md feature-boundary rule; rejected: injecting
`ProviderRegistry` into the ViewModel (cross-feature import) and moving
the provider contract to `core` (larger refactor, unnecessary for one
consumer today).

### Selection replaces drafts; provider switch resets the model

Replace `UpdateProviderIdDraft`/`SaveProviderId`/`UpdateModelNameDraft`/
`SaveModelName` actions and draft state with `SelectProvider`/
`SelectModel` actions and `availableProviders`/`availableModels` lists in
`SettingsUiState`, rendered as chips/dropdown (like CEFR). On provider
selection, the ViewModel updates `providerId`, refreshes `availableModels`,
and resets `modelName` to the provider default when the current model is
unsupported. Unknown legacy persisted values fall back to the default
provider/default model with status feedback instead of an empty/unselectable
list. Existing blank-value validation scenarios for provider/model free-text editing are superseded by the strictly-selectable spec scenarios.

## Risks / Trade-offs

- [Risk] Two sources of truth (catalog vs `AppSettings` defaults) drift → Mitigation: derive Settings defaults from the catalog/provider default and assert consistency in tests.
- [Risk] Fake/`GrokVoiceProvider` contract break affects all implementers → Mitigation: static list only, update fake in the same step, run `.\kotlin.bat check` / `test`.
- [Trade-off] Strictly selectable blocks unknown future model IDs (e.g. a saved `grok-voice-4.0`) → Accepted for now; fallback to the provider default and status message, custom entry deferred.

## Migration Plan

No storage-schema change: existing `grok_voice` / `grok-voice-3.0` values
remain valid. Unknown persisted `providerId`/`modelName` values fall back
to the default provider and its default model on load. Rollback is a
revert to free-text fields; no data migration to undo.
