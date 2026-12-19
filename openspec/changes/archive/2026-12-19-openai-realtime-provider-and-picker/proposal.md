# Proposal

## Why

STSTutor currently supports only xAI Grok Voice 3.0 as a speech-to-speech provider, and the Setup screen renders providers and models as wrapping `FilterChip` rows that do not scale cleanly or show per-provider API key readiness. Adding an OpenAI Realtime provider and replacing the chip rows with tappable list pickers—backed by per-provider API key status—gives learners choice over voice models while keeping credential management clear and isolated per provider.

## What Changes

- Add an OpenAI Realtime speech-to-speech provider (`openai_realtime` / `OpenAI Realtime`) in `livetutor/data/` implementing `SpeechToSpeechProvider` and `RealtimeVoiceSession` over OpenAI's GA Realtime WebSocket API (`wss://api.openai.com/v1/realtime`), supporting `gpt-realtime-2.1` (default) and `gpt-realtime-2.1-mini`.
- Register `OpenAiVoiceProvider` in `LiveTutorModule` alongside `GrokVoiceProvider` so it is automatically exposed via `ProviderRegistry` and `ProviderCatalog`.
- Extend `SettingsRepository` / `SettingsUiState` to expose per-provider API key presence across all available providers (`providerKeyStatus: Map<String, Boolean>`), and clear `apiKeyDraft` and visibility when switching providers.
- Replace the `FilterChip` rows for Provider and Model in `SettingsSetupScreen` with tappable list rows that open a Provider Picker and Model Picker dialog/sheet, displaying `[Key ok]` / `[No key]` status badges per provider and showing `"Not configured"` in the API Key card when the selected provider has no stored key.

## Capabilities

### New Capabilities
- `openai-realtime-provider`: Concrete OpenAI Realtime WebSocket implementation of `SpeechToSpeechProvider` supporting `gpt-realtime-2.1` and `gpt-realtime-2.1-mini`, full-duplex PCM16 audio streaming, server-side VAD barge-in, and bidirectional tool calling.

### Modified Capabilities
- `tutor-settings`: Expose per-provider API key presence across all registered providers, clear transient API key draft state on provider switch, and replace provider/model chip rows with tappable list pickers showing provider key status.

## Impact

- `shared/src/livetutor/data/`: New OpenAI Realtime provider, WebSocket socket factory, protocol DTOs, and session implementation.
- `shared/src/livetutor/di/LiveTutorModule.kt`: Register `OpenAiVoiceProvider` as `SpeechToSpeechProvider`.
- `shared/src/settings/domain/` & `shared/src/settings/data/`: Observe per-provider key presence for all available providers (reusing existing `SecureCredentialStore` per-provider storage).
- `shared/src/settings/presentation/`: Update `SettingsUiState`, `SettingsAction`, `SettingsViewModel`, and `SettingsSetupScreen` with tappable Provider/Model rows, picker dialogs/sheets, and draft reset on provider switch.
- `shared/test/`: Unit tests for `OpenAiVoiceProvider`/`OpenAiRealtimeSession`, `SettingsViewModel`, and `SettingsRepositoryImpl`.
