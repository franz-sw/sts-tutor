# toast-feedback Specification

## Purpose

Provides a cross-platform, non-blocking transient toast feedback system so ViewModels and UI components can emit status, success, and error messages that render via native platform toasts on Android without blocking callers or shifting screen layouts.

## Requirements

### Requirement: Non-blocking toast emission
The system SHALL provide a shared toast feedback manager that accepts structured toast messages (containing localized or dynamic text, duration, type, and an optional clipboard-notification flag) and enqueues them without suspending or blocking when no collector is attached.

#### Scenario: Emitting a toast without an active collector does not suspend
- **WHEN** a ViewModel or test emits a toast message while no UI collector is subscribed
- **THEN** the call returns immediately without suspending or throwing

#### Scenario: Emitting a toast with an active collector delivers the message
- **WHEN** a collector is subscribed and a toast message is emitted
- **THEN** the collector receives the message in order with its text, duration, and type preserved

### Requirement: Lifecycle-aware native toast presentation on Android
On Android, the system SHALL collect toast messages only while the host Activity is in the `STARTED` lifecycle state and display each message using the native Android `Toast` widget, cancelling any previous active toast before showing the new one.

#### Scenario: Toast is displayed natively while Activity is started
- **WHEN** a toast message is emitted while the Android Activity is in the `STARTED` state
- **THEN** the previous active toast (if any) is cancelled and a native Android `Toast` is shown with the resolved message text and mapped duration (`Short` or `Long`)

#### Scenario: Clipboard toast is suppressed on Android 12L and newer
- **WHEN** a toast message marked as a clipboard notification is emitted on Android API 32 (12L) or higher
- **THEN** the Android collector skips displaying a duplicate toast because the system already provides clipboard feedback

### Requirement: Transient status feedback replaces dismissable status hints
Transient confirmation and status updates across Settings (such as saved language, CEFR level, provider, model, API key, custom model, and prompt updates) SHALL be presented as transient toasts rather than inline dismissable hint cards.

#### Scenario: Saving a setting shows a transient toast instead of a dismissable card
- **WHEN** the user saves a valid setting or API key in Settings
- **THEN** the system emits a transient toast confirming the update and does not render a dismissable inline status hint card
