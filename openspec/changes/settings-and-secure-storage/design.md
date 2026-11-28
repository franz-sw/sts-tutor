# Design

## Context

`shared/src/settings/` currently contains only empty `domain/` and `data/` placeholders and a static `SettingsPlaceholderScreen` in `presentation/SettingsScreen.kt`. `shared/src/core/di/AppModule.kt` defines an empty `appModule = module {}`, and `androidApp/src/MainActivity.kt` starts Koin with `androidContext(applicationContext)` and `modules(appModule)`.

Key project constraints:
- Build system is JetBrains Kotlin Toolchain (`project.yaml`, `shared/module.yaml`, `libs.versions.toml`); no Gradle files may be added.
- `shared/module.yaml` targets `[ android, iosArm64, iosSimulatorArm64 ]`, while `shared/src@ios/` and `iosApp/` must remain empty/stubbed placeholders.
- Koin must use Kotlin DSL `module { … }` definitions only (no annotations or KSP), and `shared/src/` common code must not reference `androidContext`.
- `presentation/` depends only on `domain/`, never `data/`.

## Goals / Non-Goals

**Goals:**
- Define provider-agnostic settings and credential storage contracts (`AppSettings`, `CefrLevel`, `SettingsState`, `SettingsRepository`, `SecureCredentialStore`) in `shared/src/settings/domain/`.
- Implement Android Keystore-backed AES-256-GCM encryption for `SecureCredentialStore` and DataStore Preferences persistence for non-sensitive `AppSettings` in `shared/src@android/settings/data/`.
- Expose a reactive `Flow<SettingsState>` with computed `isReadyForSession` that never leaks raw API keys.
- Build an MVI `SettingsViewModel` and Compose Multiplatform `SettingsScreen` (Root/Screen split) using existing `core/presentation/design_system` components.
- Unit-test domain logic, `SettingsState` readiness computation, and `SettingsViewModel` using fake repositories in `shared/test/settings/`.

**Non-Goals:**
- Implementing iOS Keychain or `NSUserDefaults` persistence in `shared/src@ios/`.
- Implementing live speech-to-speech provider connections or validating API keys over the network against xAI/Grok endpoints (validation in this change checks local non-empty/format rules).
- Storing or managing non-BYOK auth tokens or OAuth flows.

## Decisions

### 1. Direct Android Keystore (`AES/GCM/NoPadding`) instead of `EncryptedSharedPreferences`
- **Choice**: Implement `AndroidSecureCredentialStore` using `android.security.keystore.KeyStore` (`AndroidKeyStore`) with a symmetric AES-256-GCM key (`KeyGenParameterSpec`, `PURPOSE_ENCRYPT or PURPOSE_DECRYPT`, `BLOCK_MODE_GCM`, `ENCRYPTION_PADDING_NONE`). Each API key is encrypted with a fresh random 12-byte IV, and `Base64(iv) + ":" + Base64(ciphertext)` is persisted in a dedicated private `DataStore<Preferences>` (or private `SharedPreferences` file) separate from non-sensitive settings.
- **Rationale**: `androidx.security:security-crypto` (`EncryptedSharedPreferences`) is deprecated and unmaintained. Direct Android Keystore + `javax.crypto.Cipher` is standard platform API, requires no external crypto dependency, and keeps keys hardware-backed where supported.
- **Alternative considered**: `androidx.security:security-crypto` — rejected due to deprecation.

### 2. AndroidX DataStore Preferences for non-sensitive `AppSettings`
- **Choice**: Add `androidx.datastore:datastore-preferences` to `libs.versions.toml` and `shared/module.yaml` under `dependencies@android`, and implement `AndroidSettingsDataSource` (or `AndroidSettingsRepository`) in `shared/src@android/settings/data/`.
- **Rationale**: DataStore Preferences is coroutine/Flow-native, safe against main-thread I/O blocking, and avoids `SharedPreferences` synchronization pitfalls.
- **Alternative considered**: `SharedPreferences` wrapped in `Dispatchers.IO` — simpler dependency-wise, but DataStore provides built-in reactive `Flow` emissions and atomic writes.

### 3. Platform DI wiring without modifying `shared/src@ios/`
- **Choice**: Define `settingsModule` in `shared/src/settings/di/SettingsModule.kt` (included by `appModule` in `core/di/AppModule.kt`) for common bindings (`SettingsViewModel`, `SettingsRepository` implementation if backed by a data source interface), and `androidSettingsModule` in `shared/src@android/settings/di/AndroidSettingsModule.kt` for Android-specific bindings (`SecureCredentialStore`, Android `SettingsLocalDataSource`, DataStore instances). `MainActivity.kt` registers `modules(appModule, androidSettingsModule)`.
- **Rationale**: Because `shared/module.yaml` compiles `iosArm64` and `iosSimulatorArm64`, using `expect fun` in `shared/src/` would require adding `actual` implementations in `shared/src@ios/`. Passing `androidSettingsModule` from `androidApp` keeps `shared/src@ios/` completely untouched while keeping `shared/src/` free of `androidContext`.
- **Alternative considered**: `expect/actual` Koin platform module — rejected to avoid adding active code to `shared/src@ios/`.

### 4. Reactive `SettingsState` and `isReadyForSession` computation
- **Choice**: `SettingsRepository` exposes `val settingsState: Flow<SettingsState>`, combining the persisted `AppSettings` flow with `SecureCredentialStore.observeHasKey(providerId)`. `SettingsState` holds `settings: AppSettings`, `hasApiKey: Boolean`, and `val isReadyForSession: Boolean` computed as:
  `settings.targetLanguage.isNotBlank() && settings.userLanguage.isNotBlank() && settings.providerId.isNotBlank() && settings.modelName.isNotBlank() && hasApiKey`.
- **Rationale**: Keeps credential strings out of `SettingsState` and UI state entirely, while giving downstream features (e.g., Live Tutor) a single reactive source of truth for session readiness.

### 5. Language selection UX (presets + custom/ISO code)
- **Choice**: Provide a curated list of language presets (`English`, `Hungarian`, `Spanish`, `French`, `German`) with their display names and ISO codes, plus a "Custom" option that reveals a text input for any custom language name or ISO/BCP-47 code.
- **Rationale**: Covers the common languages with one-tap selection while supporting any target or native language without hardcoding limits.

### 6. Masked API key lifecycle in Settings UI
- **Choice**: The API key text field uses `PasswordVisualTransformation` (with an optional visibility toggle for the unsaved draft only) and starts empty. When a key is stored, the UI shows a "Configured" status badge and a "Clear API Key" action that opens a confirmation dialog before calling `SecureCredentialStore.clearApiKey(providerId)`. Saving a non-blank key encrypts and stores it, clears the draft input field, and displays inline confirmation feedback.
- **Rationale**: Prevents accidental exposure of stored keys on screen while giving clear feedback and safe destructive-action confirmation.

## Risks / Trade-offs

- **Android Keystore key invalidation or device restore mismatch** → If decryption fails (`GeneralSecurityException` / `IllegalArgumentException`), catch the exception without logging the payload, remove the corrupted entry for that `providerId`, and emit `hasApiKey = false` so the user can re-enter the key cleanly.
- **Android `allowBackup` leaking encrypted preferences** → Even though ciphertext is useless without the device-bound Keystore key, `androidApp/src/AndroidManifest.xml` should exclude the encrypted credential store from cloud/device backups or keep `allowBackup="false"` / backup rules aligned.
- **DataStore singleton per process** → Create DataStore instances via top-level `Context` extension properties (one for `app_settings`, one for `secure_credentials`) so multiple Koin/Activity lifecycles never instantiate duplicate `DataStore`s for the same file.
