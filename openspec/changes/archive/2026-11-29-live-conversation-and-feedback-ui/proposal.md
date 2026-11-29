# Proposal

## Why

The speech-to-speech provider, full-duplex Android audio pipeline, vocabulary reinforcement engine, encrypted settings, and `TutorSessionController` orchestration are all implemented, but the Live Tutor tab is still a static placeholder screen. Users cannot start a voice tutoring session, see live conversation status, receive non-intrusive minor-error feedback cards, or see real-time vocabulary tracking feedback.

## What Changes

- Replace `LiveTutorPlaceholderScreen` in `shared/src/livetutor/presentation/` with a full Compose Multiplatform Live Tutor screen (`LiveTutorRoot` + `LiveTutorScreen`) backed by a new `LiveTutorViewModel` connected to `TutorSessionController`.
- Add a header showing the active Target Language, CEFR Level badge (e.g., `B2`), and live connection status indicator.
- Add a setup guardrail state when required settings or the provider API key are missing, with a call-to-action button that navigates directly to the Settings destination via an app-shell callback.
- Add a central voice status indicator with distinct visual states (`Idle`, `Connecting`, `Listening`, `User Speaking`, `Tutor Speaking`, `Error` with retry) and primary controls (`Start / End Session`, `Mute / Unmute`, and `Stop Speaking` / push-to-interrupt while the tutor is speaking).
- Add the **Non-Intrusive Minor-Issue Feedback Panel** on the Live Tutor screen: a scrollable feed (newest on top) displaying `MinorIssueFeedback` cards with what was said, the corrected form, a brief explanation in the user's native language, a category tag, and a dismiss action—without interrupting audio or blocking controls.
- Add a lightweight, auto-dismissing vocabulary activity status banner/chip when `save_unknown_vocabulary` or `log_vocabulary_practice` executes (e.g., `"Added to vocabulary: <word>"` or `"Practiced <word> (2/3)"`).
- Add KMP-safe `RECORD_AUDIO` permission request wiring (`expect`/`actual` `rememberAudioPermissionRequester`) and lifecycle-safe session teardown on navigation away, permission denial, or ViewModel disposal.
- Extend `TutorSettingsPort` with reactive settings observation (for live header metadata and setup guardrail state) and add `interruptAssistant()` to `TutorSessionController` to support manual push-to-interrupt.

## Capabilities

### New Capabilities
- `live-tutor-ui`: Compose Multiplatform Live Tutor screen, header, setup guardrail, voice status indicator, session/mute/interrupt controls, non-intrusive minor-issue feedback feed, auto-dismissing vocabulary activity banner, and permission/lifecycle handling.

### Modified Capabilities
- `ai-tutor-session-orchestration`: Add reactive settings observation on `TutorSettingsPort` and explicit assistant speech interruption on `TutorSessionController`.
- `app-navigation-shell`: Update the Live Tutor destination from placeholder to the functional Live Tutor screen and wire a cross-feature navigation callback to Settings.

## Impact

- **Domain (`shared/src/livetutor/domain/`)**: `TutorSettingsPort` gains `observeSettings(): Flow<TutorSessionSettings>`; `TutorSessionController` gains `interruptAssistant()`.
- **Core DI (`shared/src/core/di/AppModule.kt`)**: `TutorSettingsPort` implementation implements `observeSettings()`.
- **Presentation (`shared/src/livetutor/presentation/`)**: New `LiveTutorViewModel`, `LiveTutorUiState`, `LiveTutorAction`, `expect` `AudioPermissionRequester`, and `LiveTutorScreen` composables; `LiveTutorModule.kt` registers `LiveTutorViewModel`.
- **Platform (`shared/src@android/`, `shared/src@ios/`)**: `AudioPermissionRequester.kt` becomes `actual` on Android; minimal `actual` stub added in `shared/src@ios/`.
- **Navigation (`shared/src/App.kt`, `shared/src/livetutor/presentation/LiveTutorScreen.kt`)**: `livetutorEntries` receives `onNavigateToSettings: () -> Unit` callback from `App.kt`.
- **Tests (`shared/test/livetutor/`)**: Unit tests for `LiveTutorViewModel`, `TutorSessionController.interruptAssistant()`, and updated test fakes.
