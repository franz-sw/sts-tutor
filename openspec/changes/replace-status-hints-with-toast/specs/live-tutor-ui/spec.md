# Spec Delta

## MODIFIED Requirements

### Requirement: Auto-dismissing vocabulary activity status banner
When vocabulary tools record a new unknown word or a practice occurrence, the Live Tutor screen SHALL emit a transient toast notification (such as `"Added to vocabulary: <word>"` or `"Practiced <word> (2/3)"`) instead of rendering an inline dismissable status banner.

#### Scenario: Vocabulary activity notification is shown as a transient toast
- **WHEN** a vocabulary tool notification is emitted during a session
- **THEN** the system emits a transient toast containing the vocabulary activity message without rendering an inline dismissable banner

### Requirement: Safe audio permission and lifecycle handling on Android
Before starting a session on Android, the Live Tutor screen SHALL check and request `RECORD_AUDIO` permission if needed, emit a clear error toast when permission is denied, and cleanly stop any active audio session when the user navigates away from the screen or the screen is disposed.

#### Scenario: Starting session requests microphone permission when denied
- **WHEN** the user taps Start Session while `RECORD_AUDIO` permission is not granted
- **THEN** the system prompts for `RECORD_AUDIO` permission and starts the session only if granted, or emits a permission-required error toast if denied

#### Scenario: Navigating away stops active audio session
- **WHEN** the user navigates from Live Tutor to Vocabulary or Settings while a session is active
- **THEN** the active voice session and audio capture/playback are cleanly disconnected and stopped
