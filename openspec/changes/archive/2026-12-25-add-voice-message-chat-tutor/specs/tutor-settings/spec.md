# Spec Delta

## MODIFIED Requirements

### Requirement: Reactive SettingsState with computed session readiness
The system SHALL expose a reactive `Flow<SettingsState>` with `AppSettings`, per-provider key-presence status for all registered providers (including `openrouter`), `isReadyForSession` for Live Tutor, and an independent `isReadyForChat` for Chat (true when shared languages, Chat STT/TTS/voiceId/Agent settings, and required STT/TTS/Agent API keys are configured).

#### Scenario: Session readiness is false without an API key
- **WHEN** valid languages, CEFR level, provider, and model are configured but no API key is stored for `providerId`
- **THEN** `SettingsState.isReadyForSession` is `false`

#### Scenario: Session readiness becomes true once all prerequisites are met
- **WHEN** valid languages, `providerId`, and `modelName` are set and a valid API key is saved for the active `providerId`
- **THEN** `SettingsState.isReadyForSession` updates reactively to `true`

#### Scenario: Session readiness drops to false when API key is cleared
- **WHEN** the stored API key for the active `providerId` is cleared
- **THEN** `SettingsState.isReadyForSession` updates reactively to `false`

#### Scenario: Switching providers reflects each provider's own key status
- **WHEN** provider A has a stored API key and provider B does not, and the user switches `providerId` from provider A to provider B
- **THEN** `SettingsState.hasApiKey` and `SettingsState.isReadyForSession` update to `false` while provider A's key remains stored

#### Scenario: Chat readiness is independent of Live Tutor setup
- **WHEN** OpenRouter and Chat Agent (OpenAI or xAI) API keys and Chat STT/TTS/Agent models are configured while Live Tutor's selected provider has no API key
- **THEN** `SettingsState.isReadyForChat` is `true` and `SettingsState.isReadyForSession` is `false`

#### Scenario: Live Tutor readiness is independent of Chat setup
- **WHEN** Live Tutor is fully configured with its provider API key while no OpenRouter API key is configured
- **THEN** `SettingsState.isReadyForSession` is `true` and `SettingsState.isReadyForChat` is `false`

### Requirement: Compose Multiplatform Settings screen
The Settings root SHALL list Setup, Prompt, and Stats rows. Setup SHALL include shared language/CEFR controls, Live Tutor provider/model/summarization/API-key controls, independent Chat controls (STT, TTS, voice ID, Agent, auto-play, and API keys), and separate Live/Chat readiness banners. Prompt SHALL provide separate Live and Chat additional prompt editors and histories. Stats SHALL show per-model usage.

#### Scenario: Settings root shows section list
- **WHEN** the user navigates to the Settings tab
- **THEN** the root displays Setup, Prompt, and Stats rows instead of one combined settings form

#### Scenario: Settings screen renders current configuration and readiness status
- **WHEN** the user opens Setup from the Settings root
- **THEN** the screen displays shared `targetLanguage`, `userLanguage`, and `cefrLevel`, Live Tutor provider/model/key controls, Chat STT/TTS/voice/Agent/auto-play/key controls, and separate readiness status for Live Tutor and Chat

#### Scenario: Prompt sub-screen renders editor and history
- **WHEN** the user selects Prompt
- **THEN** a dedicated screen provides separate additional system prompt editors (each with Save, Reset to default, and Clear actions) and histories for Live Tutor and Chat

#### Scenario: Stats sub-screen renders usage
- **WHEN** the user selects Stats
- **THEN** a dedicated screen displays per-model daily, monthly, and total usage

#### Scenario: Selecting a provider from the provider picker list
- **WHEN** the user taps the Provider row to open the provider picker list and selects a provider
- **THEN** the list shows each available provider with its key-configured status badge, updates `providerId`, resets `modelName` to that provider's default if the previous model is unsupported, and closes the picker

#### Scenario: Selecting a model from the model picker list
- **WHEN** the user taps the Model row to open the model picker list and selects a supported model
- **THEN** the list shows all models supported by the active provider, updates `modelName`, and closes the picker

## ADDED Requirements

### Requirement: Chat STT, TTS, voice ID, Agent, and auto-play settings persistence
`AppSettings` SHALL persist Chat preferences across restarts: STT provider/model, TTS provider/model and editable voice ID, Agent provider/model, `chatAutoPlayReplies`, `chatIncludeVocabulary`, and `chatSaveSessionPermanently`.

#### Scenario: Chat defaults are initialized safely
- **WHEN** the application starts with no previously saved Chat settings
- **THEN** `AppSettings` emits `openrouter` with `elevenlabs/scribe-v3` (also supporting `deepgram/nova-3`) for STT, `openrouter` with `elevenlabs/eleven-flash-v2.5` (also supporting `elevenlabs/eleven-v4-turbo`) and voice ID `polm59PrdXp5lKpce2EG` for TTS, `grok_voice` with its default chat model for Agent, `chatAutoPlayReplies` as `true`, `chatIncludeVocabulary` as `true`, and `chatSaveSessionPermanently` as `false`

#### Scenario: Switching Chat Agent provider resets unsupported model
- **WHEN** the user switches `chatAgentProviderId` from xAI to OpenAI
- **THEN** `chatAgentModelName` resets to OpenAI's default chat model and persists across restarts

#### Scenario: Editing TTS voice ID persists across restarts
- **WHEN** the user enters a non-blank custom voice ID in Chat Setup and saves it, then restarts the app
- **THEN** `chatTtsVoiceId` emits the saved custom voice ID

### Requirement: OpenRouter API key storage in secure credentials
The system SHALL allow saving, checking status of, and clearing an API key for the `openrouter` provider in the encrypted `SecureCredentialStore`, independent of Live Tutor's xAI and OpenAI API keys.

#### Scenario: Saving OpenRouter API key updates Chat readiness without changing Live keys
- **WHEN** the user saves an OpenRouter API key in Chat Setup
- **THEN** `SecureCredentialStore` stores the key under `openrouter`, `providerKeyStatus["openrouter"]` becomes `true`, and existing xAI/OpenAI keys remain untouched

### Requirement: Separate Chat additional system prompt and history
Settings SHALL persist `chatAdditionalSystemPrompt` and a dedicated Chat prompt history independently of the Live Tutor `additionalSystemPrompt` and its history, supporting Save, Reset to default, Clear, tap-to-apply history, and delete-history actions.

#### Scenario: Updating Chat additional prompt does not alter Live Tutor prompt
- **WHEN** the user saves a custom Chat additional system prompt
- **THEN** `chatAdditionalSystemPrompt` and Chat prompt history are updated while Live Tutor's `additionalSystemPrompt` and Live prompt history remain unchanged
