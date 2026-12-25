# Tasks

## 1. Core Toast Infrastructure & DI

- [ ] 1.1 Add `UiText.kt` and `ObserveAsEvents.kt` under `shared/src/core/presentation/util/` (package `de.franzsw.ststutor.core.presentation.util`), and verify compilation with `.\kotlin.bat check`.
- [ ] 1.2 Add `ToastMessage.kt` (`ToastDuration`, `ToastType`, `ToastMessage`) and `ToastManager.kt` under `shared/src/core/presentation/platform/` (package `de.franzsw.ststutor.core.presentation.platform`), and register `single { ToastManager() }` in `appModule` (`shared/src/core/di/AppModule.kt`). Verify compilation with `.\kotlin.bat check`.
- [ ] 1.3 Add unit tests in `shared/test/core/presentation/ToastManagerTest.kt` verifying non-blocking `show(...)` emission without a collector and ordered delivery of `ToastMessage` (text, duration, type) when collected. Run `.\kotlin.bat test` and verify the new tests pass.

## 2. Android Native Toast Collector

- [ ] 2.1 Add `androidApp/src/AndroidToastCollector.kt` implementing `ComponentActivity.collectToasts(toastManager: ToastManager)` with `repeatOnLifecycle(Lifecycle.State.STARTED)`, `activeToast?.cancel()`, Android 12L+ (`Build.VERSION_CODES.S_V2`) clipboard toast suppression, and `Toast.makeText(...)` on `Dispatchers.Main.immediate`. Verify compilation with `.\kotlin.bat check`.
- [ ] 2.2 Call `collectToasts(get())` in `androidApp/src/MainActivity.kt` inside `onCreate` after Koin initialization, and verify the Android app builds with `.\kotlin.bat build`.

## 3. Replace Settings Dismissable Status Hints with Toasts

- [ ] 3.1 Inject `ToastManager` into `SettingsViewModel` (via `settingsModule` in `shared/src/settings/di/SettingsModule.kt` and constructor default `ToastManager()`), emit `ToastManager.show(...)` for all `statusMessage` updates (`ToastType.Success`, or `ToastType.Info` on provider model fallback), and remove `statusMessage` from `SettingsUiState` and `DismissFeedback` from `SettingsAction`. Verify compilation with `.\kotlin.bat check`.
- [ ] 3.2 Remove the dismissable `HintCard` block from `SettingsFeedbackSection` in `shared/src/settings/presentation/SettingsSetupScreen.kt` (keeping `validationError` `ErrorCard` intact), and verify `SettingsSetupScreen` and `SettingsPromptScreen` compile with `.\kotlin.bat check`.
- [ ] 3.3 Update `shared/test/settings/presentation/SettingsViewModelTest.kt` to assert `ToastManager.messages` emissions instead of `statusMessage`, and verify all Settings unit tests pass via `.\kotlin.bat test`.

## 4. Replace Live Tutor Vocabulary & Permission Banners with Toasts

- [ ] 4.1 Inject `ToastManager` into `LiveTutorViewModel` (via `livetutorModule` in `shared/src/livetutor/di/LiveTutorModule.kt` and constructor default `ToastManager()`), emit vocabulary activity notifications and microphone permission errors via `ToastManager.show(...)`, and remove `activeVocabularyBanner`, `permissionErrorMessage`, `DismissVocabularyBanner`, `ClearPermissionError`, and `bannerDismissJob` (keeping `MinorIssueCard`, `errorMessage`, and `summarizationError`). Verify compilation with `.\kotlin.bat check`.
- [ ] 4.2 Remove `PermissionErrorBanner` and `VocabularyActivityBanner` usages and composables from `shared/src/livetutor/presentation/LiveTutorScreen.kt`, and verify compilation with `.\kotlin.bat check`.
- [ ] 4.3 Update `shared/test/livetutor/presentation/LiveTutorViewModelTest.kt` to assert `ToastManager.messages` emissions for vocabulary notifications and permission errors, and verify all Live Tutor unit tests pass via `.\kotlin.bat test`.

## 5. Replace Chat Dismissable Error Card with Toasts

- [ ] 5.1 Inject `ToastManager` into `ChatViewModel` (via `chatModule` in `shared/src/chat/di/ChatModule.kt` and constructor default `ToastManager()`), emit recording/voice-turn/send failures via `ToastManager.show(..., type = ToastType.Error, duration = ToastDuration.Long)`, and remove `errorMessage` from `ChatUiState` and `DismissError` from `ChatAction`. Verify compilation with `.\kotlin.bat check`.
- [ ] 5.2 Remove the dismissable `ErrorCard` block from `shared/src/chat/presentation/ChatScreen.kt`, and verify compilation with `.\kotlin.bat check`.
- [ ] 5.3 Update `shared/test/chat/presentation/ChatViewModelTest.kt` to cover `ToastManager.messages` error emissions on failure, and verify all Chat unit tests pass via `.\kotlin.bat test`.

## 6. Final Verification

- [ ] 6.1 Run `.\kotlin.bat check` and `.\kotlin.bat test` across the workspace and verify all checks and unit tests pass.
