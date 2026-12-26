# tutor-settings Specification

## Purpose

Manages tutor preferences (target language, user native language, CEFR level, speech-to-speech provider, and model name), non-sensitive local persistence, reactive session-readiness state, and the Compose Multiplatform Settings screen.

## Requirements

### Requirement: Tutor settings data model and defaults
The system SHALL define a platform-agnostic `AppSettings` model containing `targetLanguage`, `userLanguage`, `cefrLevel` (`A1`, `A2`, `B1`, `B2`, `C1`, `C2`), `providerId`, `modelName`, `includeVocabularyInSession`, and per-role reasoning-effort settings for Live Tutor STS voice, Live Tutor summarization, and Chat agent (each with values `Auto`, `None`, `Minimal`, `Low`, `Medium`, `High`, `XHigh`), with defaults of `B1` for `cefrLevel`, `grok_voice` for `providerId`, `grok-voice-3.0` for `modelName`, `true` for `includeVocabularyInSession`, and `Auto` for all three reasoning-effort settings.

#### Scenario: Initial settings use safe defaults
- **WHEN** the application starts with no previously saved preferences
- **THEN** the active settings report `cefrLevel` as `B1`, `providerId` as `grok_voice`, `modelName` as `grok-voice-3.0`, and `includeVocabularyInSession` as `true`

#### Scenario: Reasoning-effort settings default to Auto
- **WHEN** the application starts with no previously saved reasoning-effort preferences (including after upgrading from a version without these settings)
- **THEN** all three per-role reasoning-effort settings report `Auto`

### Requirement: Target and user language configuration with preset and custom ISO support
The system SHALL allow users to select both `targetLanguage` (language being learned) and `userLanguage` (native/interface language for error explanations and fallback teaching) from curated presets (including English, Hungarian, Spanish, French, and German) or by entering a custom language name or ISO code.

#### Scenario: User selects preset target and user languages
- **WHEN** the user selects Spanish as `targetLanguage` and English as `userLanguage`
- **THEN** the settings store updates both language fields and reflects them in the Settings UI

#### Scenario: User enters a custom ISO language code
- **WHEN** the user enters a custom non-empty language code (such as `ja` or `pt-BR`) for `targetLanguage`
- **THEN** the system accepts and persists the custom value as `targetLanguage`

#### Scenario: Blank language value is rejected
- **WHEN** the user attempts to save a blank `targetLanguage` or `userLanguage`
- **THEN** the system displays validation feedback and does not persist the invalid blank value

### Requirement: CEFR level, provider, and model configuration
The system SHALL allow users to select any CEFR level from `A1` through `C2`, select a speech-to-speech `providerId` from the available provider list (including `grok_voice`, `openai_realtime`, and `openrouter`), and select a `modelName` supported for speech-to-speech sessions from the selected provider's built-in realtime models or user-added custom voice models. Normal text, embedding, transcription-only, or TTS-only models SHALL NOT be offered or accepted as the speech-to-speech `modelName`.

#### Scenario: User updates CEFR level and model name
- **WHEN** the user changes `cefrLevel` to `B2` and selects a built-in realtime or custom `modelName` for the active provider
- **THEN** the updated `cefrLevel` and `modelName` are persisted and emitted to observers

#### Scenario: Blank model name is rejected
- **WHEN** the user attempts to persist a blank `modelName`
- **THEN** the system displays validation feedback and retains the previous valid `modelName`

#### Scenario: Selecting a provider refreshes the model list
- **WHEN** the user selects a different `providerId`
- **THEN** the system offers that provider's built-in realtime and custom voice models, and resets `modelName` to that provider's default when the current model is not available for the new provider

#### Scenario: Text model is not offered or accepted as voice model
- **WHEN** the user opens the speech-to-speech Model picker for `openai_realtime` or `grok_voice`
- **THEN** only realtime voice models (and custom voice models) are listed, text models returned by the provider's model list are not offered, and an unsupported selection is rejected with validation feedback while the previous valid `modelName` is retained

### Requirement: Chat and text pickers offer only role-supported models
The Setup Chat STT picker SHALL offer only dedicated transcription models, the Chat TTS picker SHALL offer only dedicated speech/TTS models, and the Summarization and Chat Agent pickers SHALL offer only text chat models. Selecting a model outside the picker's role SHALL be rejected with validation feedback and SHALL NOT be persisted.

#### Scenario: LLM is not offered as Chat STT or TTS model
- **WHEN** the user opens the Chat STT or Chat TTS picker
- **THEN** text LLMs and models for the opposite audio task are not listed, and only transcription (STT) or speech/TTS (TTS) models plus custom models for that role can be selected

#### Scenario: Non-text model is not offered for summarization or chat agent
- **WHEN** the user opens the Summarization Model or Chat Agent Model picker
- **THEN** only text chat models (and custom models for that role) are listed; embedding, rerank, image, realtime-voice, and dedicated STT/TTS models are not offered

#### Scenario: Unsupported selection is rejected
- **WHEN** the user attempts to select a model that is not in the role's allowed set for the active provider
- **THEN** the system displays validation feedback, retains the previous valid model, and does not persist the unsupported model

#### Scenario: Custom model can be added in any picker
- **WHEN** the user opens any model picker (voice, summarization, Chat STT, Chat TTS, or Chat Agent) and uses Add custom model to save a custom model for that picker's role and provider
- **THEN** the custom model appears in that picker and can be selected and persisted even though it is absent from the provider catalog and filtered search results, and the Add custom model flow remains available in every picker

### Requirement: Persisted unsupported model resets to the role default
When a persisted model is not supported for its role and provider (including values saved before this filtering existed), the system SHALL fall back to that provider/role's default model instead of keeping the unsupported value active.

#### Scenario: Previously saved text model as voice model resets on load
- **WHEN** the app starts with a saved voice `modelName` that is a normal text LLM rather than a supported realtime model for the active provider
- **THEN** the active settings report the provider's default voice model and emit it to observers

#### Scenario: Custom models remain selectable for their role
- **WHEN** the user adds a custom model for a specific role and provider and selects it in that role's picker
- **THEN** the custom model is persisted as the active model for that role and is not reset by the fallback

### Requirement: Non-sensitive settings persistence across restarts
The system SHALL persist non-sensitive `AppSettings` fields, including `includeVocabularyInSession`, locally on Android so that saved preferences survive application restarts without storing API credentials in the non-sensitive preferences store.

#### Scenario: Saved preferences survive process restart
- **WHEN** the user saves `targetLanguage`, `userLanguage`, `cefrLevel`, `providerId`, and `modelName` and restarts the application
- **THEN** the repository emits the previously saved `AppSettings` values upon startup

#### Scenario: Vocabulary inclusion choice survives process restart
- **WHEN** the user sets `includeVocabularyInSession` to `false` and restarts the application
- **THEN** the repository emits `includeVocabularyInSession` as `false` upon startup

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
The Settings root SHALL list Setup, Prompt, and Stats rows. Setup SHALL include shared language/CEFR controls, Live Tutor controls, independent Chat controls, and separate Live/Chat readiness banners, with all model pickers supporting cost display, provider search, and custom models. The Live Tutor voice model row SHALL be labeled "STS Model". Setup SHALL additionally provide one reasoning-effort picker row directly below each of the STS Model, Summarization Model, and Chat Agent Model rows, styled like the other picker rows; when the selected model for a role supports no reasoning effort, that row SHALL be disabled and display "Unsupported" instead of a selectable value. Prompt SHALL provide separate Live and Chat editors and histories. Stats SHALL show Live, Chat, and Total usage cards.

#### Scenario: Settings root shows section list
- **WHEN** the user navigates to the Settings tab
- **THEN** the root displays Setup, Prompt, and Stats rows instead of one combined settings form

#### Scenario: Settings screen renders current configuration and readiness status
- **WHEN** the user opens Setup from the Settings root
- **THEN** the screen displays shared `targetLanguage`, `userLanguage`, and `cefrLevel`, Live Tutor provider/model/key controls, Chat STT/TTS/voice/Agent/auto-play/key controls, separate readiness status for Live Tutor and Chat, and a reasoning-effort picker row below the STS Model, Summarization Model, and Chat Agent Model rows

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

#### Scenario: Reasoning-effort picker lists only supported efforts
- **WHEN** the user taps a reasoning-effort row for a role whose selected model supports reasoning effort
- **THEN** the picker dialog lists `Auto` plus exactly the efforts supported by the selected provider and model for that role, and selecting one updates that role's effort setting and closes the picker

#### Scenario: Reasoning-effort row is disabled for unsupported models
- **WHEN** the selected model for a role does not support reasoning effort (such as `grok-4.20-non-reasoning` as the summarization or Chat agent model)
- **THEN** that role's reasoning-effort row is disabled, displays "Unsupported", and does not open a picker

### Requirement: Dedicated Usage section at bottom of Settings
The system SHALL provide a Stats sub-screen reachable from the Settings root displaying three elevated cards — **Live** (voice STS models above a divider and summarization LLM models below it), **Chat** (STT, TTS, and Agent LLM models), and **Total** (aggregated STS, TTS, STT, and combined LLM = Live Summarization + Chat Agent, separated by divider lines) — where every Today, This month, and Total row displays both usage units (`min`/duration, `tokens`, `chars`) and USD cost (`$`).

#### Scenario: Usage card shows daily, monthly, and total per model
- **WHEN** usage has been recorded across Live Tutor, Live Summarization, and Chat and the user opens Stats
- **THEN** the Live card displays STS and Summarization models separated by a divider, the Chat card displays STT, TTS, and Agent models, and the Total card displays STS, TTS, STT, and combined LLM rows separated by lines, with each Today, This month, and Total entry showing both units and `$` cost

#### Scenario: Combined LLM row in Total card aggregates Live Summarization and Chat Agent
- **WHEN** both Live Summarization and Chat Agent have recorded usage (including on the same model ID)
- **THEN** the Live card shows Summarization usage, the Chat card shows Agent usage, and the Total card's LLM row displays their combined tokens and USD cost

### Requirement: Optional additional system prompt setting
Settings SHALL provide a multiline **Additional System Prompt** field with **Save**, **Reset to default**, and **Clear** actions. The setting SHALL use a built-in English default when no value has been saved. Saved values, including an explicit empty value, SHALL survive app restarts. A blank prompt SHALL be valid and SHALL NOT affect session readiness.

#### Scenario: No saved prompt uses the English default
- **WHEN** the user opens Settings with no saved value for this setting, including after upgrading from a version without it
- **THEN** the field shows the built-in default: “If the user opens with a specific topic, address it immediately without an introduction or opening remarks.”

#### Scenario: Saved custom text survives a restart
- **WHEN** the user saves custom multiline text and restarts the app
- **THEN** Settings shows the saved text with its line breaks preserved

#### Scenario: Clearing or saving a blank prompt keeps it empty
- **WHEN** the user selects **Clear** or saves empty or whitespace-only text, then restarts the app
- **THEN** Settings shows an empty field, does not restore the default, and does not change session readiness on account of the empty field

#### Scenario: Reset restores the English default
- **WHEN** the user selects **Reset to default** after saving custom text or clearing the prompt
- **THEN** Settings immediately shows the built-in English text and still shows it after a restart

### Requirement: Additional system prompt history
The system SHALL persist custom additional system prompts in a most-recently-saved-first history. Saving a non-blank prompt that differs from the built-in default SHALL add it or move the existing identical entry to the top. Blank saves, Clear, and Reset to default SHALL NOT add entries.

#### Scenario: Saved custom prompt appears in history
- **WHEN** the user saves a non-blank custom additional system prompt
- **THEN** it appears as the first history entry and remains available after an app restart

#### Scenario: Duplicate save does not create a duplicate entry
- **WHEN** the user saves text identical to an existing history entry
- **THEN** the history contains one entry for that text, moved to the top

#### Scenario: Blank save, Clear, and Reset do not add history
- **WHEN** the user saves blank or whitespace-only text, selects Clear, or selects Reset to default
- **THEN** no history entry is added

#### Scenario: Selecting history applies immediately
- **WHEN** the user taps a history entry
- **THEN** its text becomes the active additional system prompt for the next live session and is shown in the editor

#### Scenario: Deleting a history entry preserves the active prompt
- **WHEN** the user deletes a history entry
- **THEN** the entry is removed, the deletion persists across an app restart, and the active prompt and editor text remain unchanged

#### Scenario: No saved custom prompts
- **WHEN** no custom additional system prompt has been saved
- **THEN** the Prompt screen shows an empty history state

### Requirement: API key draft isolation across provider switches
Switching the active provider SHALL clear any unsaved API key draft and reset API key visibility to masked so credentials entered for one provider are not carried over to another.

#### Scenario: Switching providers clears unsaved API key draft
- **WHEN** the user types an unsaved API key into the draft field (and optionally toggles visibility) and then switches to a different provider
- **THEN** the API key draft is cleared, visibility is reset to masked, and the API Key card displays `"Configured"` or `"Not configured"` for the newly selected provider

### Requirement: Summarization model configuration per provider
`AppSettings` SHALL include `summarizationModelName` (defaulting to the active provider's default summarization text model) and persist it locally across restarts. **Settings -> Setup** SHALL provide a tappable **Summarization Model** picker listing the active provider's built-in, searched, and custom text models with pricing. Switching providers SHALL reset `summarizationModelName` to the new provider's default when the current value is not available.

#### Scenario: User selects a summarization model in Setup
- **WHEN** the user opens the Summarization Model picker in Settings -> Setup and selects `grok-4.7` or a custom/searched model
- **THEN** `summarizationModelName` updates and persists across application restarts

#### Scenario: Switching providers resets unsupported summarization model
- **WHEN** the user switches `providerId` from Grok (`grok-4.7`) to OpenAI or OpenRouter
- **THEN** `summarizationModelName` resets to the new provider's default summarization model when unavailable

### Requirement: Additional system prompt toggle persistence
`AppSettings` SHALL include `useAdditionalSystemPrompt` defaulting to `true` and persist changes locally across application restarts.

#### Scenario: Toggling additional system prompt preference persists
- **WHEN** `useAdditionalSystemPrompt` is set to `false` and the application restarts
- **THEN** `AppSettings` emits `useAdditionalSystemPrompt` as `false`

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

### Requirement: Per-role reasoning-effort persistence and reset on model switch
`AppSettings` SHALL persist the three reasoning-effort settings independently across application restarts on Android. Changing a role's provider or model SHALL reset that role's effort to `Auto` when the selected effort is not supported by the newly selected model; other roles' efforts SHALL remain unchanged.

#### Scenario: Selected reasoning efforts persist across restarts
- **WHEN** the user sets the STS voice effort to `Low`, the summarization effort to `Minimal`, and the Chat agent effort to `Medium`, then restarts the application
- **THEN** the repository emits all three previously saved effort values

#### Scenario: Switching to an unsupported model resets that role's effort
- **WHEN** the summarization effort is `High` and the user switches the summarization model to `grok-4.20-non-reasoning`
- **THEN** the summarization effort resets to `Auto`, the summarization reasoning-effort row displays "Unsupported", and the STS voice and Chat agent efforts are unchanged

#### Scenario: Switching models keeps a still-supported effort
- **WHEN** the Chat agent effort is `Low` and the user switches the Chat agent model to another model that also supports `Low`
- **THEN** the Chat agent effort remains `Low` after the switch
