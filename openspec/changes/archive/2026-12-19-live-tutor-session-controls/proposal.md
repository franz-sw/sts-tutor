# Proposal

## Why

The Live Tutor loop has three recurring friction points: a running session gives no sense of elapsed time, every session unconditionally loads and grows vocabulary with no way to opt into a free-conversation session, and the minor-feedback feed can hide the newest hint when the user has scrolled down. These are small but frequent issues in the app's core practice flow.

## What Changes

- Add an elapsed-session counter to the Live Tutor voice status card, visible while a session is connecting or connected and reset for each new session.
- Add a persisted `includeVocabularyInSession` checkbox **below the Start Session button**, shown only when no session is active. When disabled, the session skips loading tracked vocabulary, omits the vocabulary tools, and generates a prompt without vocabulary-saving or reinforcement instructions.
- Auto-scroll the minor-feedback feed to the top whenever a new hint arrives so the latest hint is always visible.
- Out of scope: any "max context messages" setting. The xAI Realtime API exposes no such session parameter and the app does not maintain conversation history, so this is deferred rather than implemented as a no-op setting.

## Capabilities

### New Capabilities

None. The behavior extends existing Live Tutor, session orchestration, prompt, and settings capabilities.

### Modified Capabilities

- `live-tutor-ui`: Add an elapsed-session counter, a pre-session `includeVocabularyInSession` checkbox below the Start Session control, and automatic scrolling of the minor-feedback feed to the newest hint.
- `ai-tutor-session-orchestration`: Session startup honors the persisted vocabulary opt-in when deciding whether to load session vocabulary and which tools to register.
- `ai-tutor-prompt-and-tools`: Prompt generation omits unknown-vocabulary saving and reinforcement instructions when the vocabulary opt-in is disabled.
- `tutor-settings`: `AppSettings` gains a persisted `includeVocabularyInSession` boolean (default `true`) that survives restarts and is exposed reactively.

## Impact

- `shared/src/livetutor/presentation/`: `LiveTutorScreen`, `LiveTutorViewModel`, `LiveTutorUiState`, `LiveTutorAction`.
- `shared/src/livetutor/domain/`: `TutorSessionSettings`, `TutorSessionController`, `TutorPromptBuilder`, `TutorTools`, `TutorSettingsPort`.
- `shared/src/settings/{domain,data}/` and `shared/src@android/settings/data/`: `AppSettings`, `SettingsRepository`, `SettingsLocalDataSource`, Android DataStore key and mapping.
- `shared/src/core/di/AppModule.kt`: `TutorSettingsPort` mapping and the write path for the new preference.
- Tests under `shared/test/` and `shared/test@android/` for the ViewModel, session controller, prompt builder, settings repository, and Android DataStore persistence.
- No new dependencies and no changes to the provider protocol or `VoiceSessionConfig`.