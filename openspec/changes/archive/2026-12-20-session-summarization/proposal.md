# Proposal

## Why

Live tutoring sessions currently start with a blank conversational slate, forcing learners to re-introduce ongoing topics or lose continuity across practice days. Capturing session transcripts, summarizing them into a concise topic and summary in the target language, and allowing learners to resume from a previous session makes multi-session practice feel continuous and personalized.

## What Changes

- **Transcript Capture**: Capture user and assistant speech transcripts during every live tutoring session across both Grok Voice and OpenAI Realtime providers, tracking when pending final transcripts finish arriving at the end of a session.
- **Post-Session Summarization**: Display a **Summarize Session** action after a session ends. Show a loading indicator while waiting for pending transcripts or generating the summary, display an error if generation fails, and generate both a `topic` and `summary` in the target language using a separate text LLM from the same active provider.
- **Session Summary Persistence**: Store summarized sessions in Room DB and automatically prune older entries so only the last 50 summarized sessions are retained.
- **Pre-Session Context Selection**: When idle (where minor-feedback hints are normally shown), display a button to select a previous session via a bottom sheet filtered to the current target language. Once selected, display the truncated summary in place of the button (with options to change or clear it).
- **Additional Prompt Toggle**: Add a **Use additional prompt** checkbox directly below **Include vocabulary in this session** (stacked vertically with left-aligned checkboxes) so users can toggle their additional system prompt per session.
- **Prompt Injection**: Update prompt generation to respect the `useAdditionalSystemPrompt` toggle and append any selected previous session summary after the base prompt and optional additional prompt, introduced by `"In the last session, the following was discussed:"`.
- **Settings Summarization Model**: Add a summarization text-model setting and picker in **Settings -> Setup** for the active provider, populated with current provider text models (e.g., `grok-4.7`, `grok-4.6`, `grok-4.5` for Grok; `gpt-6.3-astra`, `gpt-5.4-mini`, etc. for OpenAI).

## Capabilities

### New Capabilities
- `session-summarization`: End-of-session transcript summarization (topic + target-language summary via provider text LLM) and Room persistence retaining the last 50 summarized sessions.

### Modified Capabilities
- `live-tutor-ui`: Add post-session summarization button/loading/error states, pre-session previous-session selector button and truncated summary card with target-language bottom sheet, and the left-aligned `Use additional prompt` checkbox below `Include vocabulary in this session`.
- `ai-tutor-prompt-and-tools`: Conditionally include `additionalSystemPrompt` based on `useAdditionalSystemPrompt` and append the selected previous session summary after it with a leading context line.
- `ai-tutor-session-orchestration`: Collect session transcript turns, expose transcript-ready and summarization state, and accept an optional selected previous session summary when starting a session.
- `speech-to-speech-provider`: Add vendor-agnostic transcript events to `VoiceSessionEvent` (implemented by Grok Voice and OpenAI Realtime sessions).
- `tutor-settings`: Persist `useAdditionalSystemPrompt` and `summarizationModelName`, and expose a summarization model picker in Settings -> Setup.

## Impact

- **Live Tutor (`shared/src/livetutor/`)**: `VoiceSessionEvent`, `GrokRealtimeProtocol`/`Session`, `OpenAiRealtimeProtocol`/`Session`, `TutorSessionController`, `TutorPromptBuilder`, `LiveTutorViewModel`, `LiveTutorUiState`, `LiveTutorScreen`, and a new Ktor REST text-summarization client + Room DAO/entity/repository (or shared DB).
- **Settings (`shared/src/settings/`)**: `AppSettings`, `SettingsLocalDataSource`, `SettingsRepository`, `ProviderCatalog`, `SettingsViewModel`, `SettingsUiState`, `SettingsSetupScreen`.
- **Core / DI (`shared/src/core/`)**: `RegistryProviderCatalog`, `LiveTutorModule`, `SettingsModule`, and Room database migration/setup.
