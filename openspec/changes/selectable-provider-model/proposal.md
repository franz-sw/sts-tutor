# Proposal

## Why

Provider and model in Settings are free-text fields, so a typo or unknown
`providerId`/`modelName` is only discovered when a live session fails to
resolve or connect. Making them selectable from the locally implemented
lists (for now just Grok) prevents invalid configuration at entry time and
keeps Settings consistent with the existing CEFR/language chip selectors.

## What Changes

- Replace the free-text Provider ID and Model Name editors (with Save
  buttons) with selectable controls backed by local lists.
- Provider options are sourced from the registered local implementations
  (today only `grok_voice` / xAI Grok Voice 3.0) with human-readable display
  names.
- Model options are sourced per-provider from a supported-models list on
  the speech-to-speech provider contract. For Grok this lists
  `grok-voice-3.0` (default) and `grok-voice-latest`.
- Selection is strictly list-based: no free-text custom entry for provider
  or model. Blank/unknown saved values are no longer a valid user-editable
  state.
- Changing the selected provider refreshes the model list and, when the
  current model is not supported by the new provider, resets the model to
  that provider's default. Session readiness is then recomputed.
- Out of scope: remote fetching of models (e.g. `GET /v1/models`), new
  providers, and free-text custom provider/model entry.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `tutor-settings`: CEFR/provider/model configuration requirement changes
  from free-text `providerId`/`modelName` editing to strictly selectable
  provider and model lists; readiness and Settings-screen requirements
  follow the selected values.
- `speech-to-speech-provider`: provider contract requirement changes to
  expose the provider's supported model list (with a default) in a
  vendor-agnostic form, consumed without vendor coupling.
- `grok-voice-provider`: provider requirement changes to publish its
  supported model list (`grok-voice-3.0` default, `grok-voice-latest`)
  alongside its existing identity/session behavior.

## Impact

- Affected specs: `tutor-settings`, `speech-to-speech-provider`,
  `grok-voice-provider` (delta specs only; no new capabilities).
- Affected code: `settings` Settings screen/ViewModel/actions/state,
  `SpeechToSpeechProvider` contract and its fake, `GrokVoiceProvider`
  model list, DI wiring, and Settings/provider/ViewModel tests.
- No new dependencies or network calls. The local (static) list source is
  chosen over remote fetch, so behavior stays offline-safe and
  deterministic.
