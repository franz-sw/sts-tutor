# Design

## Context

`STSTutor` already isolates speech-to-speech providers behind `SpeechToSpeechProvider`, `ProviderRegistry`, and `ProviderCatalog`, and stores API keys per `providerId` in `AndroidSecureCredentialStore`. However, only `GrokVoiceProvider` is implemented, `SettingsRepositoryImpl` only observes `hasKey` for the currently active `providerId`, and `SettingsSetupScreen` renders providers and models as wrapping `FilterChip` rows. See `proposal.md` for motivation.

## Goals / Non-Goals

**Goals:**
- Implement `OpenAiVoiceProvider` (`id = "openai_realtime"`) and its full-duplex WebSocket session using OpenAI's GA Realtime API (`gpt-realtime-2.1` and `gpt-realtime-2.1-mini`).
- Expose per-provider API key presence (`providerKeyStatus: Map<String, Boolean>`) across all registered providers so the UI can badge providers in the picker.
- Replace provider/model chip rows in `SettingsSetupScreen` with tappable list rows that open dedicated Provider and Model picker dialogs/sheets.
- Clear transient `apiKeyDraft` and `isApiKeyVisible` state when switching providers.

**Non-Goals:**
- Sharing a common Realtime WebSocket base class between Grok and OpenAI (protocols evolve independently; keeping them separate in `livetutor/data/` avoids premature coupling).
- Supporting OpenAI's separate `/v1/live/sessions` API or deprecated `gpt-realtime` / `gpt-realtime-mini` models.
- Custom free-text model IDs or custom base URLs.

## Decisions

### 1. Dedicated OpenAI Realtime files in `livetutor/data/`
- **Choice**: Add `OpenAiVoiceProvider.kt`, `OpenAiRealtimeSocket.kt`, `OpenAiRealtimeProtocol.kt`, and `OpenAiRealtimeSession.kt` in `shared/src/livetutor/data/`, mirroring the structure of `GrokVoiceProvider` and `GrokRealtimeSession`. Register `OpenAiVoiceProvider` in `LiveTutorModule` via `bind SpeechToSpeechProvider::class`.
- **Rationale**: `ProviderRegistry` already collects `getAll<SpeechToSpeechProvider>()`. Keeping OpenAI's DTOs and event parsing separate from Grok's prevents vendor-specific schema quirks (e.g., GA `session.update` with `type = "realtime"`, `response.output_audio.delta` vs `response.audio.delta`, and `output_audio_format` / `audio.output.format`) from leaking into Grok or domain code.
- **Alternative considered**: Abstracting a shared `BaseRealtimeSession`. Rejected because subtle differences in session initialization, audio delta event names, and error payloads make separate, focused implementations easier to test and maintain.

### 2. Observing per-provider key status in `SettingsRepositoryImpl`
- **Choice**: Inject `ProviderCatalog` into `SettingsRepositoryImpl` (or pass provider IDs) and combine `credentialStore.observeHasKey(provider.id)` across `providerCatalog.availableProviders()` alongside `localDataSource.settings`, populating `SettingsState.providerKeyStatus: Map<String, Boolean>` (defaulting to `emptyMap()` for backward compatibility). `hasApiKey` remains `providerKeyStatus[appSettings.providerId] ?: false` (falling back to `observeHasKey(appSettings.providerId)` if catalog is empty).
- **Rationale**: `SecureCredentialStore` already stores keys per `providerId` and exposes `observeHasKey(providerId): Flow<Boolean>`. Combining those flows in `SettingsRepositoryImpl` keeps `SecureCredentialStore` unchanged and reactive when keys are saved or cleared.
- **Alternative considered**: Adding `observeAllKeys()` to `SecureCredentialStore`. Rejected to avoid extra DataStore key-enumeration coupling and keep `SecureCredentialStore` minimal.

### 3. Tappable rows + Picker Dialogs in `SettingsSetupScreen`
- **Choice**: Replace the `FlowRow` of `FilterChip`s inside the "Speech-to-Speech Provider" card with two tappable selector rows (showing label, current selection, and a chevron/indicator) that trigger `AlertDialog` or `ModalBottomSheet` pickers (`showProviderPicker: Boolean`, `showModelPicker: Boolean` in `SettingsUiState` or local UI state via `SettingsAction`). Each provider row in the Provider Picker renders its `displayName`, selection indicator, and a `"Key configured"` / `"No key"` badge from `state.providerKeyStatus`.
- **Rationale**: Matches the user's choice (Option B), scales cleanly as model lists grow, and gives immediate visibility into which providers already have a stored BYOK key without leaving Setup.
- **Alternative considered**: `ExposedDropdownMenuBox` or inline radio lists. Rejected in favor of dedicated picker dialogs/sheets that accommodate longer model names and key status badges cleanly.

### 4. Clearing `apiKeyDraft` on provider switch
- **Choice**: In `SettingsViewModel.onAction(SettingsAction.SelectProvider)`, reset `apiKeyDraft = ""` and `isApiKeyVisible = false` in `_uiState`.
- **Rationale**: Prevents an unsaved API key typed for one provider from being accidentally saved under a newly selected provider.

## Risks / Trade-offs

- **OpenAI GA vs Beta Realtime schema drift** → Verify `session.update` and server event names (`response.output_audio.delta`, `response.output_audio.done`, `response.function_call_arguments.done` / `conversation.item.done`) against OpenAI GA Realtime documentation and cover all client/server serialization paths with unit tests using a fake `OpenAiSocketFactory`.
- **Audio sample rate alignment** → OpenAI Realtime uses 24 kHz PCM16 (`audio/pcm` at 24000 Hz) by default; `OpenAiRealtimeProtocol` should map `AudioFormat` sample rate/encoding explicitly and log/emit `VoiceSessionEvent.Error` on unsupported configurations.
