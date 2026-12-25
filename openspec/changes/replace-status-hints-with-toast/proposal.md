# Proposal

## Why

Several screens currently render transient status updates and dismissable error/hint banners inline (`HintCard` in Settings Setup/Prompt, `VocabularyActivityBanner` and `PermissionErrorBanner` in Live Tutor, and dismissable `ErrorCard` in Chat). These inline banners shift screen layout, require manual dismissal or per-ViewModel auto-dismiss timers, and duplicate feedback plumbing across features. Replacing them with a shared, non-blocking KMP `ToastManager` that renders via native `android.widget.Toast` on Android keeps screens uncluttered and unifies transient user feedback.

## What Changes

- **Add shared KMP toast infrastructure** in `shared/src/core/presentation/` following the KMP Toast Setup pattern:
  - `UiText` (supporting `DynamicString` and Compose `StringResource` with `asString()` and `asStringSuspending()`).
  - `ToastMessage`, `ToastDuration` (`Short`, `Long`), and `ToastType` (`Info`, `Success`, `Error`).
  - `ToastManager` singleton backed by `Channel.BUFFERED` + `BufferOverflow.DROP_OLDEST` and non-suspending `show(...)` overloads (`trySend`) so ViewModels and tests never block when no collector is attached.
  - `ObserveAsEvents` lifecycle-safe flow collector for Compose targets.
  - Register `ToastManager` as a singleton in `core/di/AppModule.kt` (`appModule`).
- **Wire Android native toast collection** in `androidApp/src/`:
  - Add `ComponentActivity.collectToasts(toastManager: ToastManager)` using `repeatOnLifecycle(Lifecycle.State.STARTED)`, `activeToast?.cancel()`, Android 12L+ clipboard notification suppression, and `android.widget.Toast.makeText(...)`.
  - Call `collectToasts(get())` in `MainActivity.onCreate(...)` after Koin initialization.
- **Replace dismissable status/hint/error banners with `ToastManager.show(...)`**:
  - **Settings** (`SettingsViewModel`, `SettingsUiState`, `SettingsAction`, `SettingsSetupScreen`, `SettingsPromptScreen`): Emit `ToastType.Success` / `ToastType.Info` toasts for all `statusMessage` updates (saved languages, CEFR level, provider/model changes and resets, API keys saved/cleared, custom models saved/deleted, prompts updated). Remove `statusMessage` from `SettingsUiState`, `SettingsAction.DismissFeedback`, and the dismissable `HintCard` from `SettingsFeedbackSection` (keeping inline `validationError` `ErrorCard` for form validation).
  - **Live Tutor** (`LiveTutorViewModel`, `LiveTutorUiState`, `LiveTutorAction`, `LiveTutorScreen`):
    - Emit vocabulary activity notifications (`"Added to vocabulary: <word>"`, `"Practiced <word> (X/3)"`, maintenance transitions) via `ToastManager.show(...)` instead of `activeVocabularyBanner`, `VocabularyActivityBanner`, `LiveTutorAction.DismissVocabularyBanner`, and `bannerDismissJob`.
    - Emit microphone permission errors (`permissionErrorMessage`) via `ToastManager.show(..., type = ToastType.Error, duration = ToastDuration.Long)` instead of `PermissionErrorBanner` and `LiveTutorAction.ClearPermissionError`.
    - Keep `MinorIssueCard` pedagogical correction cards and `summarizationError` / `VoiceVisualState.Error` inline as required by domain rules.
  - **Chat** (`ChatViewModel`, `ChatUiState`, `ChatAction`, `ChatScreen`):
    - Emit transient Chat errors (recording start/capture failure, voice turn failure, send message failure) via `ToastManager.show(..., type = ToastType.Error, duration = ToastDuration.Long)` instead of the dismissable `ErrorCard`, `ChatUiState.errorMessage`, and `ChatAction.DismissError`.
- **Update unit tests** for `ToastManager`, `SettingsViewModel`, `LiveTutorViewModel`, and `ChatViewModel`.

## Capabilities

### New Capabilities
- `toast-feedback`: Cross-platform non-blocking transient toast feedback (`ToastManager`, `ToastMessage`, `UiText`, `ObserveAsEvents`) with lifecycle-aware native `android.widget.Toast` collection on Android.

### Modified Capabilities
- `live-tutor-ui`: Replace the inline auto-dismissing vocabulary activity banner and dismissable permission error banner with transient toast feedback via `ToastManager`.
- `chat-tutor-ui`: Replace the inline dismissable Chat error card with transient error toast feedback via `ToastManager`.

## Impact

- **Core presentation & DI**: `shared/src/core/presentation/util/`, `shared/src/core/presentation/platform/`, `shared/src/core/di/AppModule.kt`.
- **Android entry point**: `androidApp/src/MainActivity.kt` and `androidApp/src/AndroidToastCollector.kt`.
- **Feature presentation layers**: `settings/presentation/` + `settings/di/`, `livetutor/presentation/` + `livetutor/di/`, `chat/presentation/` + `chat/di/`.
- **Tests**: `shared/test/core/presentation/`, `shared/test/settings/presentation/SettingsViewModelTest.kt`, `shared/test/livetutor/presentation/LiveTutorViewModelTest.kt`, `shared/test/chat/presentation/ChatViewModelTest.kt`.
- **Dependencies**: No new external dependencies required (`kotlinx.coroutines`, `androidx.lifecycle`, `compose.components.resources`, and `koin` are already configured).
