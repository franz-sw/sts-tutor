# Tasks

## 1. Dependencies & Manifest Setup

- [x] 1.1 Add `androidx-datastore-preferences` to `libs.versions.toml` and `shared/module.yaml` (`dependencies@android`), and run `.\kotlin.bat check` to verify the Kotlin Toolchain resolves the dependency cleanly.

## 2. Settings Domain Contracts & Models

- [x] 2.1 Create `CefrLevel`, `AppSettings` (with defaults `cefrLevel = B1`, `providerId = "grok_voice"`, `modelName = "grok-voice-3.0"`), `LanguageOption` presets, and `SettingsState` (with computed `isReadyForSession`) in `shared/src/settings/domain/`.
- [x] 2.2 Define `SettingsRepository` (with `val settingsState: Flow<SettingsState>` and update methods) and `SecureCredentialStore` (provider-scoped `saveApiKey`, `getApiKey`, `clearApiKey`, `hasApiKey`, `observeHasKey`) interfaces in `shared/src/settings/domain/`.
- [x] 2.3 Add unit tests in `shared/test/settings/domain/SettingsStateTest.kt` covering `AppSettings` defaults and `isReadyForSession` edge cases (missing key, blank languages, blank model/provider, all valid), and verify with `.\kotlin.bat test`.

## 3. Data Layer & Android Secure Storage

- [x] 3.1 Create `SettingsLocalDataSource` interface in `shared/src/settings/data/` and `SettingsRepositoryImpl` combining `SettingsLocalDataSource` and `SecureCredentialStore` into `Flow<SettingsState>`; add unit tests in `shared/test/settings/data/SettingsRepositoryImplTest.kt` using in-memory fakes and verify with `.\kotlin.bat test`.
- [x] 3.2 Implement `AndroidSettingsLocalDataSource` using AndroidX DataStore Preferences in `shared/src@android/settings/data/` to persist `targetLanguage`, `userLanguage`, `cefrLevel`, `providerId`, and `modelName`.
- [x] 3.3 Implement `AndroidSecureCredentialStore` in `shared/src@android/settings/data/` using Android Keystore (`AES/GCM/NoPadding` with random 12-byte IV) and a dedicated private DataStore Preferences store, ensuring no plaintext credentials are written to disk or logged, and handling decryption failures gracefully.
- [x] 3.4 Verify `androidApp/src/AndroidManifest.xml` backup configuration excludes or disables backup for encrypted credential storage, and run `.\kotlin.bat build` to verify Android compilation.

## 4. Presentation (MVI ViewModel & Compose UI)

- [x] 4.1 Create `SettingsUiState`, `SettingsAction`, `SettingsEvent`, and `SettingsViewModel` in `shared/src/settings/presentation/`, handling language selection (presets + custom ISO input), CEFR level, provider/model updates, masked API key draft/save/clear confirmation, and validation feedback.
- [x] 4.2 Add unit tests in `shared/test/settings/presentation/SettingsViewModelTest.kt` covering initial load, preset/custom language updates, blank-field validation, API key save/clear confirmation, and reactive `isReadyForSession` updates; verify with `.\kotlin.bat test`.
- [x] 4.3 Replace `SettingsPlaceholderScreen` in `shared/src/settings/presentation/SettingsScreen.kt` with `SettingsRoot` + `SettingsScreen` Compose Multiplatform UI wired via `koinViewModel()` in `settingsEntries`, including session readiness banner, language selectors, CEFR chips, provider/model fields, masked API key input, clear confirmation dialog, and inline validation/confirmation feedback.

## 5. Koin Dependency Injection & Integration Verification

- [x] 5.1 Create `settingsModule` in `shared/src/settings/di/SettingsModule.kt` and include it in `appModule` (`shared/src/core/di/AppModule.kt`), and create `androidSettingsModule` in `shared/src@android/settings/di/AndroidSettingsModule.kt` registered in `androidApp/src/MainActivity.kt` alongside `appModule`.
- [x] 5.2 Run `.\kotlin.bat check`, `.\kotlin.bat test`, and `.\kotlin.bat build` to verify full workspace compilation, Koin DSL wiring, and passing unit tests with zero Gradle files and `shared/src@ios/` untouched.
