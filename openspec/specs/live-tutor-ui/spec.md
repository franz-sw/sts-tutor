# live-tutor-ui Specification

## Purpose

Provides the Compose Multiplatform Live Tutor voice conversation screen, including session status and language/CEFR header, setup guardrail, voice activity visualization, primary voice controls, non-intrusive minor-issue feedback feed, auto-dismissing vocabulary notifications, and safe audio permission and lifecycle handling.

## Requirements

### Requirement: Live Tutor header displays language, CEFR level, and connection status
The Live Tutor screen SHALL display a header showing the active target language, the user's CEFR level badge (such as `B2`), and the current session connection status.

#### Scenario: Header reflects configured language, CEFR level, and connection state
- **WHEN** the user opens the Live Tutor screen with target language `es` and CEFR level `B2` while disconnected
- **THEN** the header displays `es` (or its display label), the `B2` CEFR badge, and a disconnected connection indicator

#### Scenario: Header updates reactively after settings change
- **WHEN** the user changes the target language or CEFR level in Settings and returns to the Live Tutor screen
- **THEN** the Live Tutor header displays the updated target language and CEFR level

### Requirement: Setup guardrail blocks session start when configuration is incomplete
When required settings or the active provider API key are missing, the Live Tutor screen SHALL present a setup guardrail card with a primary call-to-action button that navigates directly to Settings, and SHALL disable starting a voice session.

#### Scenario: API key is missing
- **WHEN** the user views the Live Tutor screen while no API key is configured for the active provider
- **THEN** the screen displays a setup guardrail explaining that configuration is required, disables starting a session, and shows a button to open Settings

#### Scenario: Tapping the guardrail action navigates to Settings
- **WHEN** the user taps the setup guardrail button to configure Settings
- **THEN** the app navigates to the Settings destination

### Requirement: Central voice status indicator reflects live session states
The Live Tutor screen SHALL display a central voice status indicator with distinct visual states for `Idle`, `Connecting`, `Listening`, `User Speaking`, `Tutor Speaking`, and `Error` (with a retry action).

#### Scenario: Visual states track active voice turn-taking
- **WHEN** the session transitions through connecting, connected idle listening, user speech active, and tutor speech active
- **THEN** the central voice status indicator updates to display `Connecting`, `Listening`, `User Speaking`, and `Tutor Speaking` respectively

#### Scenario: Error state surfaces failure details and retry action
- **WHEN** the session enters an error state with a diagnostic message
- **THEN** the central voice status indicator displays the `Error` state with the error message and a retry control

### Requirement: Primary voice session controls
The Live Tutor screen SHALL provide controls to start or end a tutoring session, mute or unmute the microphone during an active session, and interrupt the tutor when the tutor is speaking.

#### Scenario: Starting and ending a session
- **WHEN** the user taps Start Session while ready and with microphone permission granted, and later taps End Session
- **THEN** the session connects and transitions to active controls, and tapping End Session disconnects the session and stops audio

#### Scenario: Muting and unmuting the microphone
- **WHEN** the user toggles Mute during an active session
- **THEN** microphone capture is muted and the button reflects the muted state until toggled again

#### Scenario: Interrupting the tutor while speaking
- **WHEN** the tutor is speaking and the user taps the Stop Speaking / Interrupt control
- **THEN** assistant audio playback is flushed immediately and the tutor speaking state clears

### Requirement: Non-intrusive minor-issue feedback feed
When minor errors are reported during a session, the Live Tutor screen SHALL append feedback cards to a scrollable feed ordered newest-first without interrupting audio playback or blocking voice controls.

#### Scenario: Minor issue card displays correction details in newest-first order
- **WHEN** two minor issues are reported sequentially during a session
- **THEN** the second issue appears at the top of the feedback feed, and each card shows what was said, the corrected form, the native-language explanation, an optional category tag, and a dismiss button

#### Scenario: Dismissing a minor issue card removes it from the feed
- **WHEN** the user taps the dismiss button on a minor-issue feedback card
- **THEN** that card is removed from the visible feed without affecting the active voice session

### Requirement: Auto-dismissing vocabulary activity status banner
When vocabulary tools record a new unknown word or a practice occurrence, the Live Tutor screen SHALL emit a transient toast notification (such as `"Added to vocabulary: <word>"` or `"Practiced <word> (2/3)"`) instead of rendering an inline dismissable status banner.

#### Scenario: Vocabulary activity banner appears and auto-dismisses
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

### Requirement: Bottom-right daily usage chip
The Live Tutor screen SHALL display a compact chip in the bottom-right corner showing today's logged usage (duration, tokens, and USD cost) for the currently selected model, and updating live during an active session as turns complete.

#### Scenario: Chip reflects active model daily usage
- **WHEN** the user views the Live Tutor screen with model `grok-voice-3.0` selected and `125` seconds and `$0.0500` logged today
- **THEN** the bottom-right chip displays today's formatted usage (`2m 05s` and `$0.0500`) for `grok-voice-3.0`

#### Scenario: Chip updates live during an active voice session
- **WHEN** a live voice session is active and a response completes with reported token usage or elapsed duration
- **THEN** the usage chip updates live to reflect the current session's accumulated tokens/duration and USD cost

### Requirement: Elapsed session counter
While a tutoring session is connecting or connected, the Live Tutor screen SHALL display an elapsed-time counter in the voice status area. The counter SHALL start from zero for each session, advance in whole seconds while connected, and reset when the session ends.

#### Scenario: Counter appears and advances during an active session
- **WHEN** the session transitions to connected and remains active for 65 seconds
- **THEN** the voice status area displays an elapsed counter of `1m 05s`

#### Scenario: Counter is not shown when no session is active
- **WHEN** the Live Tutor screen is idle with no connecting or connected session
- **THEN** no elapsed-session counter is displayed

#### Scenario: Counter restarts for a new session
- **WHEN** a session ends and the user later starts and connects a new session
- **THEN** the counter starts again from zero rather than continuing the previous session's elapsed time

### Requirement: Pre-session vocabulary inclusion control
When no tutoring session is active, the Live Tutor screen SHALL display an `includeVocabularyInSession` checkbox labelled "Include vocabulary in this session" below the Start Session control. The checkbox SHALL reflect the persisted preference, SHALL persist changes across app restarts, and SHALL be hidden while a session is connecting or connected.

#### Scenario: Checkbox reflects the persisted preference while idle
- **WHEN** the user opens Live Tutor with no active session and the saved `includeVocabularyInSession` value is `false`
- **THEN** an unchecked "Include vocabulary in this session" checkbox is displayed below the Start Session control

#### Scenario: Checkbox is hidden during an active session
- **WHEN** a tutoring session is connecting or connected
- **THEN** the vocabulary inclusion checkbox is not displayed

#### Scenario: Toggled preference survives restart
- **WHEN** the user changes the checkbox and restarts the application
- **THEN** the checkbox reflects the saved `includeVocabularyInSession` value

### Requirement: Newest minor-issue feedback stays visible
When a new minor-issue feedback card is added to the feed, the Live Tutor screen SHALL scroll the feed so the newest card is visible at the top, preserving newest-first ordering without interrupting the active voice session.

#### Scenario: New hint arrives while the user is scrolled down
- **WHEN** the user has scrolled down the minor-feedback feed and a new minor issue is reported
- **THEN** the feed scrolls to the top and the new card is visible as the first item

#### Scenario: Feed ordering remains newest-first after auto-scroll
- **WHEN** two minor issues are reported sequentially while the feed is visible
- **THEN** the second issue is displayed above the first after the feed scrolls to the top

### Requirement: Pre-session additional prompt inclusion control
When no tutoring session is active, the Live Tutor screen SHALL display a `useAdditionalSystemPrompt` checkbox labelled "Use additional prompt" directly below the "Include vocabulary in this session" checkbox, with both checkboxes stacked vertically and aligned by their left edges. The checkbox SHALL reflect the persisted preference, SHALL persist changes across app restarts, and SHALL be hidden while a session is connecting or connected.

#### Scenario: Both pre-session checkboxes align vertically on the left when idle
- **WHEN** the user views the Live Tutor screen with no active session
- **THEN** "Use additional prompt" appears directly below "Include vocabulary in this session" with both checkboxes left-aligned, and both checkboxes are hidden while connecting or connected

#### Scenario: Toggled additional prompt preference survives restart
- **WHEN** the user unchecks "Use additional prompt" and restarts the application
- **THEN** the checkbox remains unchecked

### Requirement: Post-session summarization control with loading and error states
When a tutoring session ends with captured conversation activity, the Live Tutor screen SHALL display a "Summarize Session" action. The control SHALL show a loading indicator and remain disabled while waiting for pending final transcript events or while generating the summary, and SHALL display an error message if summarization fails.

#### Scenario: Summarize button shows loading while finalizing transcript or generating
- **WHEN** a session has just ended and pending transcript events are still arriving or the summary request is in flight
- **THEN** the "Summarize Session" control displays a loading indicator and prevents duplicate requests

#### Scenario: Successful summarization hides the summarize action and confirms completion
- **WHEN** the user taps "Summarize Session" and summarization succeeds
- **THEN** the summary is saved and the post-session summarize action clears or shows completion feedback without errors

#### Scenario: Summarization error is displayed to the user
- **WHEN** summarization fails due to a provider or network error
- **THEN** the Live Tutor screen displays the error message and allows retrying summarization

### Requirement: Pre-session previous session selector and truncated summary preview
When no tutoring session is active and no minor-issue feedback cards are displayed, the Live Tutor screen SHALL show a button in the feedback hints area to select a previous summarized session. Tapping it SHALL open a bottom sheet listing saved summaries matching the current `targetLanguage` (with topic, timestamp, and preview). When a previous session is selected, its summary SHALL be displayed truncated in place of the button, with controls to change or clear the selection.

#### Scenario: Selecting a previous session from the bottom sheet
- **WHEN** the user taps the previous-session button while idle
- **THEN** a bottom sheet opens displaying saved summaries for the active `targetLanguage` only, and selecting one closes the sheet and replaces the button with the truncated summary

#### Scenario: Clearing a selected previous session restores the selector button
- **WHEN** a previous session summary is displayed in the hints area and the user taps Clear
- **THEN** the selected previous session is cleared and the selector button is displayed again

#### Scenario: Active session hides the previous-session selector
- **WHEN** a tutoring session starts
- **THEN** the pre-session selector button or summary preview is replaced by the live minor-feedback feed area

### Requirement: Live Summary usage and cost display
When a Live Tutor session summary is generated, the Live Tutor screen SHALL display a compact usage and cost indicator (tokens and USD cost) for that summarization call.

#### Scenario: Completed summarization displays tokens and cost
- **WHEN** the user taps "Summarize Session" and summarization succeeds with `1,240` tokens and `$0.0021` cost
- **THEN** the Live Tutor screen displays the summary confirmation along with the formatted token count and USD cost
