# Tasks

## 1. Session Orchestration & Port Extensions

- [x] 1.1 Add `fun observeSettings(): Flow<TutorSessionSettings>` to `TutorSettingsPort` in `shared/src/livetutor/domain/TutorPorts.kt` and implement it in `shared/src/core/di/AppModule.kt` by mapping `settingsRepository.settingsState` with `credentialStore.getApiKey(providerId)`; verify existing `TutorSettingsPort` callers compile and `LiveTutorModuleTest` passes.
- [x] 1.2 Add `suspend fun interruptAssistant()` to `TutorSessionController` in `shared/src/livetutor/domain/TutorSessionController.kt` (flushing `audioController`, invoking `currentSession?.interrupt()`, and clearing `isAssistantSpeaking`); add unit tests in `shared/test/livetutor/domain/TutorSessionControllerTest.kt` and verify `.\kotlin.bat test` passes.

## 2. KMP Audio Permission Wrapper

- [x] 2.1 Declare `expect class AudioPermissionRequester` and `expect @Composable fun rememberAudioPermissionRequester(onResult: (AudioPermissionState) -> Unit = {}): AudioPermissionRequester` in `shared/src/livetutor/presentation/AudioPermissionRequester.kt`, update `shared/src@android/livetutor/presentation/AudioPermissionRequester.kt` to `actual`, and add a minimal `actual` stub in `shared/src@ios/livetutor/presentation/AudioPermissionRequester.ios.kt`; verify `.\kotlin.bat build` succeeds.

## 3. Live Tutor Presentation State & ViewModel

- [x] 3.1 Create `LiveTutorUiState.kt` (`VoiceVisualState`, `isConfigured`, `visibleMinorIssues`, `activeVocabularyBanner`, permission/error fields) and `LiveTutorAction.kt` in `shared/src/livetutor/presentation/`; verify compilation.
- [x] 3.2 Implement `LiveTutorViewModel` in `shared/src/livetutor/presentation/LiveTutorViewModel.kt` (combining `TutorSessionController.uiState` and `TutorSettingsPort.observeSettings()`, handling `StartSession`/`EndSession`/`ToggleMute`/`InterruptAssistant`/`RetrySession`, tracking `dismissedIssueIds`, auto-dismissing `activeVocabularyBanner`, and exposing `onScreenDisposed()`/`onAppStopped()`/`onCleared()` teardown) and register it in `shared/src/livetutor/di/LiveTutorModule.kt`; write unit tests in `shared/test/livetutor/presentation/LiveTutorViewModelTest.kt` covering guardrail readiness, voice state mapping, issue dismissal (newest-first), banner auto-dismiss, and lifecycle stop, and verify `.\kotlin.bat test` passes.

## 4. Live Tutor Compose Screen & Navigation Wiring

- [x] 4.1 Replace `LiveTutorPlaceholderScreen` in `shared/src/livetutor/presentation/LiveTutorScreen.kt` with `LiveTutorRoot` (wiring `koinViewModel()`, `rememberAudioPermissionRequester()`, `DisposableEffect` onDispose, and `ON_STOP` lifecycle observer) and stateless `LiveTutorScreen` (header with target language, CEFR badge, connection status; setup guardrail card with Settings CTA; central voice status indicator for `Idle`, `Connecting`, `Listening`, `User Speaking`, `Tutor Speaking`, `Error` with retry; Start/End, Mute/Unmute, and Stop Speaking controls; auto-dismissing vocabulary activity banner; and scrollable newest-first minor-issue feedback feed with dismiss button).
- [x] 4.2 Update `livetutorEntries` in `shared/src/livetutor/presentation/LiveTutorScreen.kt` and `shared/src/App.kt` to pass `onNavigateToSettings = { selectTopLevelRoute(backStack, SettingsRoute) }`; verify `.\kotlin.bat check` and `.\kotlin.bat build` pass with zero errors.
