# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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
