# secure-credential-storage Specification

## Purpose

Provides provider-scoped BYOK API key management through a platform-agnostic `SecureCredentialStore` contract, Android Keystore-backed encrypted persistence, and masked UI entry with save/clear confirmation and validation.

## Requirements

### Requirement: Provider-scoped secure credential store contract
The system SHALL define a platform-agnostic `SecureCredentialStore` interface supporting storing, retrieving, checking presence of, and clearing an API key scoped by `providerId`.

#### Scenario: Stored API key is isolated per provider
- **WHEN** an API key is saved for `grok_voice` and a different key is saved for another `providerId`
- **THEN** retrieving or clearing the key for one `providerId` returns or removes only that provider's credential without affecting other providers

### Requirement: Encrypted credential persistence via Android Keystore
The Android implementation of `SecureCredentialStore` SHALL encrypt API keys using an Android Keystore-managed key before persisting ciphertext to local storage, and MUST NOT write plaintext API keys to disk, backups, or logs.

#### Scenario: API key is encrypted at rest and survives app restart
- **WHEN** the user saves an API key on Android and restarts the application
- **THEN** the persisted storage contains only encrypted ciphertext and no plaintext key, and `SecureCredentialStore` decrypts and returns the original key for that `providerId`

#### Scenario: API key is never emitted in logs or public UI state
- **WHEN** an API key is saved, loaded, or cleared
- **THEN** neither the raw API key nor decrypted credential string appears in application logs or `SettingsState`

### Requirement: Masked API key UI entry with save and clear confirmation
The Settings screen SHALL mask API key input by default, display whether a key is currently stored for the active provider, validate non-empty input before saving, and provide explicit confirmation feedback when a key is saved or cleared.

#### Scenario: Saving a valid API key shows confirmation and clears raw input
- **WHEN** the user enters a non-empty API key and confirms Save
- **THEN** the key is encrypted and stored for the active `providerId`, the input field is cleared/masked, a save confirmation message is displayed, and stored-key status updates to configured

#### Scenario: Saving an empty or whitespace-only API key shows validation error
- **WHEN** the user attempts to save a blank API key
- **THEN** the system displays a validation error message and leaves any existing stored credential unchanged

#### Scenario: Clearing a stored API key requires confirmation and removes the credential
- **WHEN** a key is stored for the active `providerId` and the user confirms clearing the API key
- **THEN** the credential is removed from `SecureCredentialStore`, stored-key status updates to not configured, and a clear confirmation message is displayed
