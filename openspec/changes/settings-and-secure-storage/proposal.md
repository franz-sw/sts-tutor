# Proposal

## Why

STSTutor requires user-configurable language, CEFR level, speech-to-speech provider, and model preferences alongside a bring-your-own-key (BYOK) API credential before any live tutoring session can connect. Today the Settings destination is a static placeholder with no persistence or credential storage, preventing the app from configuring or validating session readiness.

## What Changes

- Define KMP domain models (`AppSettings`, `CefrLevel`, `SettingsState`, `LanguageOption`) and `SettingsRepository` / `SecureCredentialStore` contracts in `shared/src/settings/domain/`.
- Implement non-sensitive settings persistence and Android Keystore-backed encrypted API key storage in `shared/src/settings/data/` (`src/` + `src@android/`), ensuring API keys are never stored in plaintext or logged.
- Replace the Settings placeholder UI in `shared/src/settings/presentation/` with a Compose Multiplatform Settings screen and MVI ViewModel supporting target language (preset + custom/ISO code), user/native language, CEFR level (`A1`–`C2`), provider ID, editable model name, and masked API key management (save/clear confirmation and validation feedback).
- Expose a reactive `Flow<SettingsState>` with a computed `isReadyForSession` flag so downstream features (such as Live Tutor) can observe session readiness without coupling to Settings internals or vendor protocols.
- Wire Settings repository, credential store, and ViewModel bindings into Koin (`shared/src/core/di/` and Android platform module).

## Capabilities

### New Capabilities
- `tutor-settings`: Manages non-sensitive tutor preferences (`targetLanguage`, `userLanguage`, `cefrLevel`, `providerId`, `modelName`), reactive `SettingsState` with `isReadyForSession`, local persistence, and the Compose Multiplatform Settings UI.
- `secure-credential-storage`: Provides provider-scoped BYOK API key storage via a KMP `SecureCredentialStore` contract and Android Keystore-backed encryption, with masked UI entry, validation, and explicit clear/save flows.

### Modified Capabilities
- `app-navigation-shell`: Updates `settingsEntries` from a static placeholder screen to the functional Settings screen while keeping Live Tutor and Vocabulary as placeholders.

## Impact

- **Code**: `shared/src/settings/{domain,data,presentation}/`, `shared/src@android/settings/data/`, `shared/src/core/di/`, `androidApp/src/MainActivity.kt`, and `shared/test/settings/`.
- **Dependencies**: Adds AndroidX DataStore Preferences (or equivalent KMP/Android persistence) in `libs.versions.toml` and `shared/module.yaml` (`dependencies@android` / `dependencies` as appropriate); uses standard Android Keystore (`android.security.keystore`) and `javax.crypto` AES-GCM on Android without external crypto wrappers.
- **Specs**: Introduces `tutor-settings` and `secure-credential-storage`, and updates `app-navigation-shell`.
