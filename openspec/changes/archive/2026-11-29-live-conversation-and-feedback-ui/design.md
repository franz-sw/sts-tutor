# Design

## Context

See `proposal.md` for motivation and scope. Currently:
- `TutorSessionController` (`shared/src/livetutor/domain/TutorSessionController.kt`) orchestrates settings validation, provider resolution, prompt building, full-duplex audio, and tool execution, exposing `StateFlow<TutorSessionUiState>`.
- `LiveTutorScreen.kt` (`shared/src/livetutor/presentation/LiveTutorScreen.kt`) is a static placeholder with no ViewModel, no permission flow, and no lifecycle teardown.
- `AudioPermissionRequester.kt` (`shared/src@android/livetutor/presentation/AudioPermissionRequester.kt`) already implements `rememberAudioPermissionRequester`, but only in `src@android/` with no `expect` declaration in `shared/src/`.
- `TutorSettingsPort` (`shared/src/livetutor/domain/TutorPorts.kt`) only exposes `suspend fun getCurrentSettings()`, so `livetutor` cannot reactively observe target language, CEFR level, or API-key readiness.
- `App.kt` wires `livetutorEntries(backStack)` without a cross-feature callback to navigate to `SettingsRoute`.

## Goals / Non-Goals

**Goals:**
- Deliver a responsive, MVI-structured Live Tutor UI (`LiveTutorViewModel`, `LiveTutorUiState`, `LiveTutorAction`, `LiveTutorRoot`, `LiveTutorScreen`) in `shared/src/livetutor/presentation/`.
- Keep `livetutor` strictly decoupled from `settings` and `vocabulary` feature modules (communicating only through `TutorSettingsPort` and `App.kt` navigation callbacks).
- Surface non-intrusive minor-issue cards (newest-first) and auto-dismissing vocabulary activity banners without interrupting audio or blocking controls.
- Ensure `RECORD_AUDIO` permission is requested before starting capture and active audio/WebSocket sessions are cleanly torn down on navigation away, `ON_STOP`, or ViewModel disposal.

**Non-Goals:**
- Background/foreground-service voice sessions when the app is backgrounded or screen-locked.
- Modifying Grok Voice protocol, `VocabularyReinforcementEngine`, or `SettingsScreen`.
- Implementing real iOS audio permission UI (only a minimal `actual` stub in `shared/src@ios/` to keep KMP commonMain compiling).

## Decisions

### 1. Reactive Settings Observation via `TutorSettingsPort`
- **Decision**: Add `fun observeSettings(): Flow<TutorSessionSettings>` to `TutorSettingsPort` in `shared/src/livetutor/domain/TutorPorts.kt` and implement it in `shared/src/core/di/AppModule.kt` by mapping `settingsRepository.settingsState` (which already reactively combines `AppSettings` and `observeHasKey(providerId)`) and fetching the API key from `SecureCredentialStore`.
- **Rationale**: `LiveTutorViewModel` needs live target language, CEFR level, and `isConfigured` readiness for the header and setup guardrail without importing `SettingsRepository` or `SettingsState`.
- **Alternative considered**: Injecting `SettingsRepository` directly into `LiveTutorViewModel`. Rejected because it violates the project's feature-isolation rule.

### 2. Manual Interruption via `TutorSessionController.interruptAssistant()`
- **Decision**: Add `suspend fun interruptAssistant()` to `TutorSessionController`, which calls `audioController.flushPlayback()`, `currentSession?.interrupt()`, and sets `isAssistantSpeaking = false`.
- **Rationale**: `RealtimeVoiceSession.interrupt()` and `AudioController.flushPlayback()` already exist; exposing a single controller method keeps audio/session orchestration inside `TutorSessionController` and enables the Push-to-Interrupt / Stop Speaking button.
- **Alternative considered**: Calling `AudioController.flushPlayback()` directly from the ViewModel. Rejected because it would bypass `currentSession?.interrupt()` and leave `TutorSessionController` state out of sync.

### 3. MVI State, Dismissals, and Auto-Dismissing Vocabulary Banner in `LiveTutorViewModel`
- **Decision**: Keep `TutorSessionController` focused on session orchestration, and manage UI-specific concerns in `LiveTutorViewModel`:
  - Derive `VoiceVisualState` (`Idle`, `Connecting`, `Listening`, `UserSpeaking`, `TutorSpeaking`, `Error`) from `TutorSessionUiState`.
  - Track `dismissedIssueIds: Set<String>` in the ViewModel (resetting when a new session starts) and expose `visibleMinorIssues` ordered newest-first (`asReversed()`).
  - Watch `vocabularyNotifications` for newly added items; show the latest item in `activeVocabularyBanner` and schedule a 3.5-second coroutine delay to auto-dismiss it (cancelled and replaced if a newer notification arrives).
- **Rationale**: Keeps `TutorSessionUiState` clean and avoids mutating domain lists for pure UI dismissals or timers.

### 4. KMP-Safe `expect`/`actual` Audio Permission Requester
- **Decision**: Add `expect class AudioPermissionRequester` and `expect @Composable fun rememberAudioPermissionRequester(...)` in `shared/src/livetutor/presentation/AudioPermissionRequester.kt`, mark the existing `shared/src@android/livetutor/presentation/AudioPermissionRequester.kt` as `actual`, and add a minimal `actual` stub in `shared/src@ios/livetutor/presentation/AudioPermissionRequester.ios.kt`.
- **Rationale**: Reuses the existing Android `ActivityResultContracts.RequestPermission()` implementation while keeping `LiveTutorScreen.kt` 100% in `shared/src/`.
- **Alternative considered**: Passing a permission lambda from `MainActivity` through `App()`. Rejected as unnecessary boilerplate when `expect`/`actual` fits cleanly inside `livetutor/presentation/`.

### 5. Lifecycle-Safe Audio Session Teardown
- **Decision**:
  - In `LiveTutorRoot`, attach `DisposableEffect(Unit) { onDispose { viewModel.onScreenDisposed() } }` so switching tabs via `NavigationBar` (which removes `LiveTutorRoute` from `NavBackStack`) immediately calls `controller.stop()`.
  - Also observe `Lifecycle.Event.ON_STOP` via `LifecycleEventEffect` in `LiveTutorRoot` to stop an active session if the user backgrounds the app.
  - In `LiveTutorViewModel.onCleared()`, launch `controller.stop()` in `NonCancellable` context on a cleanup scope as a final fallback.
- **Rationale**: Navigation 3's `selectTopLevelRoute` clears the back stack when switching tabs, which disposes `LiveTutorRoot`, whereas `koinViewModel()` may remain scoped to the `ComponentActivity` `ViewModelStoreOwner`. Relying only on `onCleared()` would leave audio running when switching to Vocabulary or Settings.

### 6. Cross-Feature Navigation Callback
- **Decision**: Update `livetutorEntries(backStack: NavBackStack<NavKey>, onNavigateToSettings: () -> Unit)` and pass `{ selectTopLevelRoute(backStack, SettingsRoute) }` from `App.kt`.
- **Rationale**: Matches the `app-navigation-shell` spec rule that features never import other feature routes and cross-feature navigation uses app-shell callbacks.

## Risks / Trade-offs

- **Backgrounding stops active session** → `ON_STOP` disconnects the voice session cleanly. Acceptable for initial Android-only release without a foreground service; can be relaxed later if background audio is added.
- **Permission permanently denied** → `AudioPermissionRequester` already detects `PermanentlyDenied`; UI will surface a clear message instructing the user to enable microphone permission in Android app settings.
- **Rapid vocabulary tool bursts** → Auto-dismiss timer job is cancelled and restarted on each new `VocabularyActivityNotification`, ensuring the newest notification always gets its full display window.
