# Tasks

## 1. OpenAI Realtime Provider (`livetutor/data/` & DI)

- [x] 1.1 Create `OpenAiRealtimeProtocol.kt` in `shared/src/livetutor/data/` with GA Realtime client/server JSON DTOs (`session.update`, `input_audio_buffer.append`, `response.cancel`, `conversation.item.create`, `response.create`, `response.output_audio.delta`, `response.output_audio.done`, `input_audio_buffer.speech_started`, `input_audio_buffer.speech_stopped`, function call completion events, and error payloads), and verify with unit tests covering serialization and event parsing.
- [x] 1.2 Create `OpenAiRealtimeSocket.kt` in `shared/src/livetutor/data/` implementing `KtorOpenAiSocketFactory` connecting to `wss://api.openai.com/v1/realtime?model=<modelName>` with `Authorization: Bearer <apiKey>`, and verify compilation with `.\kotlin.bat check`.
- [ ] 1.3 Create `OpenAiRealtimeSession.kt` and `OpenAiVoiceProvider.kt` in `shared/src/livetutor/data/` (`id = "openai_realtime"`, `displayName = "OpenAI Realtime"`, models `gpt-realtime-2.1` default and `gpt-realtime-2.1-mini`), and verify lifecycle, audio streaming, VAD barge-in, tool round-trip, and auth error handling with unit tests using a fake `OpenAiSocketFactory` via `.\kotlin.bat test`.
- [ ] 1.4 Register `OpenAiVoiceProvider` in `shared/src/livetutor/di/LiveTutorModule.kt` (`bind SpeechToSpeechProvider::class`), and verify `ProviderRegistry` and `RegistryProviderCatalog` expose both `grok_voice` and `openai_realtime` via unit tests.

## 2. Per-Provider Key Status & Draft Isolation (`settings/domain` & `settings/data`)

- [ ] 2.1 Add `providerKeyStatus: Map<String, Boolean> = emptyMap()` to `SettingsState` in `shared/src/settings/domain/SettingsState.kt`, preserving existing `hasApiKey` and `isReadyForSession` semantics, and verify existing tests still compile and pass.
- [ ] 2.2 Update `SettingsRepositoryImpl` (and `SettingsModule.kt` if `ProviderCatalog` is injected) to combine `credentialStore.observeHasKey(id)` for all registered providers into `SettingsState.providerKeyStatus`, and verify reactive updates across multiple providers with unit tests in `SettingsRepositoryImplTest` via `.\kotlin.bat test`.

## 3. Provider & Model List Pickers (`settings/presentation`)

- [ ] 3.1 Update `SettingsUiState.kt` and `SettingsAction.kt` to include `providerKeyStatus: Map<String, Boolean>`, picker visibility flags (`showProviderPicker`, `showModelPicker`), and open/dismiss actions for both pickers; verify compilation with `.\kotlin.bat check`.
- [ ] 3.2 Update `SettingsViewModel.kt` to map `providerKeyStatus` from `SettingsState`, handle picker open/dismiss actions, and clear `apiKeyDraft` and reset `isApiKeyVisible = false` when `SelectProvider` switches providers; verify with `SettingsViewModel` unit tests via `.\kotlin.bat test`.
- [ ] 3.3 Update `SettingsSetupScreen.kt` to replace the Provider and Model `FilterChip` rows with tappable selector rows and `ProviderPickerDialog` / `ModelPickerDialog` (showing radio selection and `"Key configured"` / `"No key"` badges on providers, plus `"Configured"` / `"Not configured"` in the API Key card), and verify with `.\kotlin.bat check` and `.\kotlin.bat test`.

## 4. Final Verification

- [ ] 4.1 Run `.\kotlin.bat check` and `.\kotlin.bat test` across the full project and confirm all checks and unit tests pass.
