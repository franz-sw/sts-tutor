# Spec Delta

## MODIFIED Requirements

### Requirement: CEFR level, provider, and model configuration
The system SHALL allow users to select any CEFR level from `A1` through `C2`, select a speech-to-speech `providerId` from the available provider list (including `grok_voice`, `openai_realtime`, and `openrouter`), and select a `modelName` from the selected provider's built-in, searched, or user-added custom models.

#### Scenario: User updates CEFR level and model name
- **WHEN** the user changes `cefrLevel` to `B2` and selects a built-in, searched, or custom `modelName` for the active provider
- **THEN** the updated `cefrLevel` and `modelName` are persisted and emitted to observers

#### Scenario: Blank model name is rejected
- **WHEN** the user attempts to persist a blank `modelName`
- **THEN** the system displays validation feedback and retains the previous valid `modelName`

#### Scenario: Selecting a provider refreshes the model list
- **WHEN** the user selects a different `providerId`
- **THEN** the system offers that provider's built-in and custom models, and resets `modelName` to that provider's default when the current model is not available for the new provider

### Requirement: Compose Multiplatform Settings screen
The Settings root SHALL list Setup, Prompt, and Stats rows. Setup SHALL include shared language/CEFR controls, Live Tutor controls, independent Chat controls, and separate Live/Chat readiness banners, with all model pickers supporting cost display, provider search, and custom models. Prompt SHALL provide separate Live and Chat editors and histories. Stats SHALL show Live, Chat, and Total usage cards.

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
- **THEN** a dedicated screen displays Live, Chat, and Total elevated cards with Today, This month, and Total usage units and USD costs

#### Scenario: Selecting a provider from the provider picker list
- **WHEN** the user taps the Provider row to open the provider picker list and selects a provider
- **THEN** the list shows each available provider with its key-configured status badge, updates `providerId`, resets `modelName` to that provider's default if the previous model is unavailable, and closes the picker

#### Scenario: Selecting a model from the model picker list
- **WHEN** the user taps any model row to open the model picker, optionally searches or adds a custom model, and selects an entry
- **THEN** the picker displays each model's current USD cost, updates the selected model setting, and closes the picker

### Requirement: Dedicated Usage section at bottom of Settings
The system SHALL provide a Stats sub-screen reachable from the Settings root displaying three elevated cards — **Live** (voice STS models above a divider and summarization LLM models below it), **Chat** (STT, TTS, and Agent LLM models), and **Total** (aggregated STS, TTS, STT, and combined LLM = Live Summarization + Chat Agent, separated by divider lines) — where every Today, This month, and Total row displays both usage units (`min`/duration, `tokens`, `chars`) and USD cost (`$`).

#### Scenario: Usage card shows daily, monthly, and total per model
- **WHEN** usage has been recorded across Live Tutor, Live Summarization, and Chat and the user opens Stats
- **THEN** the Live card displays STS and Summarization models separated by a divider, the Chat card displays STT, TTS, and Agent models, and the Total card displays STS, TTS, STT, and combined LLM rows separated by lines, with each Today, This month, and Total entry showing both units and `$` cost

#### Scenario: Combined LLM row in Total card aggregates Live Summarization and Chat Agent
- **WHEN** both Live Summarization and Chat Agent have recorded usage (including on the same model ID)
- **THEN** the Live card shows Summarization usage, the Chat card shows Agent usage, and the Total card's LLM row displays their combined tokens and USD cost

### Requirement: Summarization model configuration per provider
`AppSettings` SHALL include `summarizationModelName` (defaulting to the active provider's default summarization text model) and persist it locally across restarts. **Settings -> Setup** SHALL provide a tappable **Summarization Model** picker listing the active provider's built-in, searched, and custom text models with pricing. Switching providers SHALL reset `summarizationModelName` to the new provider's default when the current value is not available.

#### Scenario: User selects a summarization model in Setup
- **WHEN** the user opens the Summarization Model picker in Settings -> Setup and selects `grok-4.7` or a custom/searched model
- **THEN** `summarizationModelName` updates and persists across application restarts

#### Scenario: Switching providers resets unsupported summarization model
- **WHEN** the user switches `providerId` from Grok (`grok-4.7`) to OpenAI or OpenRouter
- **THEN** `summarizationModelName` resets to the new provider's default summarization model when unavailable

### Requirement: Chat STT, TTS, voice ID, Agent, and auto-play settings persistence
`AppSettings` SHALL persist Chat preferences across restarts: STT provider/model, TTS provider/model and editable voice ID, Agent provider/model (supporting `grok_voice`, `openai_realtime`, and `openrouter`), `chatAutoPlayReplies`, `chatIncludeVocabulary`, and `chatSaveSessionPermanently`.

#### Scenario: Chat defaults are initialized safely
- **WHEN** the application starts with no previously saved Chat settings
- **THEN** `AppSettings` emits `openrouter` with `elevenlabs/scribe-v3` (also supporting `deepgram/nova-3`) for STT, `openrouter` with `elevenlabs/eleven-flash-v2.5` (also supporting `elevenlabs/eleven-v4-turbo`) and voice ID `polm59PrdXp5lKpce2EG` for TTS, `grok_voice` with its default chat model for Agent, `chatAutoPlayReplies` as `true`, `chatIncludeVocabulary` as `true`, and `chatSaveSessionPermanently` as `false`

#### Scenario: Switching Chat Agent provider resets unsupported model
- **WHEN** the user switches `chatAgentProviderId` between `grok_voice`, `openai_realtime`, and `openrouter`
- **THEN** `chatAgentModelName` resets to the new provider's default chat model if unavailable and persists across restarts

#### Scenario: Editing TTS voice ID persists across restarts
- **WHEN** the user enters a non-blank custom voice ID in Chat Setup and saves it, then restarts the app
- **THEN** `chatTtsVoiceId` emits the saved custom voice ID
