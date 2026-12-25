# Design

## Context

See `proposal.md` for motivation and scope, and `specs/` for behavioral requirements. Currently, `shared/src/core/presentation/` contains only `design_system/` and `navigation/` without `UiText`, `ObserveAsEvents`, or a shared toast mechanism. `androidApp/src/MainActivity.kt` initializes Koin with `appModule` and hosts `App()`.

## Goals / Non-Goals

**Goals:**
- Introduce a KMP-ready, non-blocking `ToastManager` and supporting `UiText` / `ObserveAsEvents` utilities in `shared/src/core/presentation/`.
- Render toasts natively via `android.widget.Toast` in `androidApp/` with `STARTED` lifecycle gating.
- Remove all dismissable transient status/hint/error banners from Settings, Live Tutor, and Chat ViewModels/Screens and route them through `ToastManager`.
- Preserve Koin Kotlin DSL conventions and keep `shared/` free of Android `Context` or `Toast` imports.

**Non-Goals:**
- Replacing non-dismissable inline validation errors (`SettingsUiState.validationError`), readiness guardrails, empty-state `HintCard`s, `MinorIssueCard` pedagogical feedback cards, or `VoiceVisualState.Error` / `summarizationError`.
- Implementing iOS/Desktop/Web toast collectors (the repository currently targets Android only, with `iosApp/` and `src@ios/` as placeholders).
- Adding Compose UI or E2E tests (per project rules, verification is unit-test only).

## Decisions

1. **Core presentation utilities & package placement**
   - Place `UiText.kt` and `ObserveAsEvents.kt` in `de.franzsw.ststutor.core.presentation.util`.
   - Place `ToastMessage.kt` (`ToastDuration`, `ToastType`, `ToastMessage`) and `ToastManager.kt` in `de.franzsw.ststutor.core.presentation.platform`.
   - *Rationale*: Mirrors the KMP Toast Setup architecture and existing `core/presentation/` layout without creating a new Kotlin Toolchain module.
   - *Alternative considered*: Putting `ToastManager` in `core/domain/` — rejected because `ToastMessage` depends on `UiText` (Compose resources) and is purely a presentation concern.

2. **Non-blocking `Channel.BUFFERED` + `DROP_OLDEST` with `trySend`**
   - `ToastManager` exposes `val messages: Flow<ToastMessage>` backed by `Channel<ToastMessage>(Channel.BUFFERED, BufferOverflow.DROP_OLDEST)` and non-suspending `show(...)` overloads.
   - *Rationale*: ViewModels can fire-and-forget from any coroutine or synchronous action handler without suspending in unit tests or Compose previews when no collector is attached.

3. **Koin registration & ViewModel constructor compatibility**
   - Register `single { ToastManager() }` in `appModule` (`shared/src/core/di/AppModule.kt`).
   - Inject `toastManager: ToastManager` into `SettingsViewModel`, `LiveTutorViewModel`, and `ChatViewModel` via `get()` in `settingsModule`, `livetutorModule`, and `chatModule`, with a default value `toastManager: ToastManager = ToastManager()` on the ViewModel constructors.
   - *Rationale*: Default constructor arguments keep existing test helpers compiling while allowing tests to pass a dedicated `ToastManager` instance and assert emitted messages via Turbine/Flow.

4. **Android native `Toast` collector in `androidApp/`**
   - Add `androidApp/src/AndroidToastCollector.kt` defining `ComponentActivity.collectToasts(toastManager: ToastManager)` using `lifecycleScope.launch`, `repeatOnLifecycle(Lifecycle.State.STARTED)`, `activeToast?.cancel()`, `Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2 && message.isClipboardNotification` skip, and `Toast.makeText(...)` on `Dispatchers.Main.immediate`.
   - Call `collectToasts(get())` in `MainActivity.onCreate` after Koin initialization.
   - *Rationale*: Keeps `android.widget.Toast` strictly in `androidApp/` and respects Android lifecycle so backgrounded activities never trigger toasts.

5. **Scoped replacement of dismissable status/hint banners**
   - **Settings**: Remove `SettingsUiState.statusMessage`, `SettingsAction.DismissFeedback`, and the `HintCard` block in `SettingsFeedbackSection` (used by both `SettingsSetupScreen` and `SettingsPromptScreen`). Emit `ToastManager.show(..., type = ToastType.Success)` (or `ToastType.Info` when provider switch falls back to default model) in `SettingsViewModel`. Keep `SettingsUiState.validationError` inline `ErrorCard`.
   - **Live Tutor**: Remove `LiveTutorUiState.activeVocabularyBanner`, `LiveTutorUiState.permissionErrorMessage`, `LiveTutorAction.DismissVocabularyBanner`, `LiveTutorAction.ClearPermissionError`, `bannerDismissJob`, `VocabularyActivityBanner`, and `PermissionErrorBanner`. Emit vocabulary notifications as `ToastType.Info` / `ToastType.Success` toasts and permission errors as `ToastType.Error` (`ToastDuration.Long`) toasts. Keep `MinorIssueCard`, `VoiceVisualState.Error`, and `summarizationError` inline.
   - **Chat**: Remove `ChatUiState.errorMessage`, `ChatAction.DismissError`, and the dismissable `ErrorCard` in `ChatScreen`. Emit recording/turn/send failures as `ToastType.Error` (`ToastDuration.Long`) toasts in `ChatViewModel`.

## Risks / Trade-offs

- **Native Android `Toast` ignores `ToastType` styling**: On Android, `Toast.makeText` renders a uniform system toast regardless of `ToastType.Info`/`Success`/`Error`. → Acceptable per the KMP Toast Setup rule requiring native `android.widget.Toast` on Android; `ToastType` is still preserved on `ToastMessage` for tests and future multiplatform `SnackbarHost` targets.
- **Rapid consecutive status updates**: `activeToast?.cancel()` replaces an earlier toast immediately when a new one arrives. → Desirable for rapid settings taps so stale messages do not queue for seconds.
