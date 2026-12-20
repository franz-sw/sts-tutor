# ai-tutor-session-orchestration Specification

## Purpose

Orchestrates the end-to-end lifecycle of a live AI language-tutoring voice session by connecting user settings, stored credentials, session vocabulary, full-duplex audio, and a speech-to-speech provider into an observable UI state stream.

## Requirements

### Requirement: Session startup validates readiness and loads session context
When starting a tutoring session, the system SHALL read the active settings, verify a non-empty API key exists for the selected provider, resolve the provider, build system instructions, and connect audio and the voice session. When `includeVocabularyInSession` is enabled, startup SHALL also fetch active targeting and due maintenance vocabulary for the target language and register the vocabulary tools; when disabled, startup SHALL skip the vocabulary fetch and register only non-vocabulary tools.

#### Scenario: Successful session startup when ready
- **WHEN** a session start is requested while target language, user language, provider, model name, and a non-empty API key are configured
- **THEN** the system transitions connection state through connecting to connected, starts audio capture/playback, and opens a voice session with the generated system instructions, the target language, and tool definitions

#### Scenario: Startup fails when API key is missing
- **WHEN** a session start is requested and no API key is stored for the active provider
- **THEN** the system does not connect to the provider or start audio, and surfaces an error state indicating missing credentials

#### Scenario: Startup fails when provider is unavailable
- **WHEN** a session start is requested for a provider identifier that is not registered
- **THEN** the system does not start audio and surfaces an error state indicating the provider could not be resolved

#### Scenario: Session startup with vocabulary inclusion disabled
- **WHEN** a session starts while `includeVocabularyInSession` is disabled
- **THEN** the system does not fetch session vocabulary, registers only non-vocabulary tools, and connects with instructions that contain no vocabulary-saving or reinforcement guidance

### Requirement: Full-duplex audio and voice session event bridging
While a session is active, the system SHALL forward captured microphone audio chunks to the voice session, forward incoming assistant audio chunks to audio playback, and interrupt/flush playback when the user starts speaking.

#### Scenario: Microphone audio flows to provider
- **WHEN** the audio controller emits captured PCM chunks during an active session
- **THEN** the system forwards those chunks to the connected voice session

#### Scenario: Assistant audio flows to playback and updates speaking state
- **WHEN** the voice session emits assistant speaking state changes and audio output chunks
- **THEN** the system updates the observable speaking state and routes audio chunks to playback

#### Scenario: User barge-in interrupts assistant playback
- **WHEN** the voice session emits a user speech started event while the assistant is speaking
- **THEN** the system flushes audio playback and updates the observable listening/speaking state accordingly

### Requirement: Mute control toggles microphone capture state
The system SHALL allow toggling microphone mute during a session and reflect the active mute state in the observable UI state.

#### Scenario: Muting and unmuting during an active session
- **WHEN** the caller toggles mute on and then off
- **THEN** the audio controller mute state and the observable UI state `isMuted` both reflect `true` and then `false`

### Requirement: Observable session UI state includes feedback and vocabulary notifications
The system SHALL expose a reactive `StateFlow<TutorSessionUiState>` containing connection state, assistant speaking state, user speaking/listening state, active mute state, the current session's `MinorIssueFeedback` list, and recent vocabulary activity notifications.

#### Scenario: Minor issue feedback accumulates per session
- **WHEN** minor issues are reported during an active session
- **THEN** each `MinorIssueFeedback` item is appended to the current session's list in `TutorSessionUiState`

#### Scenario: Vocabulary activity notifications reflect tool outcomes
- **WHEN** an unknown word is saved or a tracked word is practiced during the session
- **THEN** the observable UI state emits a subtle vocabulary activity notification summarizing the action and updated progress

#### Scenario: Starting a new session clears prior session feedback
- **WHEN** a new tutoring session is started after a previous session ended
- **THEN** the previous session's `MinorIssueFeedback` list and transient notifications are cleared

### Requirement: Clean session teardown on stop or fatal error
Stopping a session or encountering a non-recoverable provider error SHALL disconnect the voice session, stop audio capture/playback, cancel active bridging coroutines, and return the connection state to disconnected.

#### Scenario: Explicit session stop
- **WHEN** stop is requested during an active session
- **THEN** the voice session is disconnected, audio is stopped, and the observable state transitions to disconnected

#### Scenario: Non-recoverable provider error
- **WHEN** the voice session emits a non-recoverable error event
- **THEN** the system tears down audio and session resources, records the error message, and transitions to disconnected

### Requirement: Reactive settings observation for session readiness and header metadata
The session orchestration settings port SHALL expose a reactive stream of `TutorSessionSettings` so the presentation layer can observe the active target language, CEFR level, and configuration readiness without coupling to the settings feature module.

#### Scenario: Settings updates propagate reactively to live tutor observers
- **WHEN** the user updates the target language, CEFR level, or provider API key in Settings
- **THEN** the settings port stream emits the updated `TutorSessionSettings` reflecting the new values and credential presence

### Requirement: Manual assistant speech interruption
The session controller SHALL support explicitly interrupting assistant speech during an active session by flushing local audio playback, sending an interrupt signal to the active voice session, and clearing the assistant speaking state.

#### Scenario: Caller interrupts assistant while speaking
- **WHEN** `interruptAssistant()` is invoked while the assistant is speaking in an active session
- **THEN** audio playback is flushed immediately, `interrupt()` is sent to the voice session, and `isAssistantSpeaking` updates to `false`

### Requirement: Session duration logging per active model
When a connected voice session ends via explicit stop, provider disconnect, or non-recoverable error, the session controller SHALL record the elapsed connected duration in whole seconds for the model configured at session start.

#### Scenario: Connected session logs elapsed seconds once on stop
- **WHEN** a session using `grok-voice-3.0` transitions to connected and is stopped 45 seconds later
- **THEN** `TutorUsagePort.addUsage("grok-voice-3.0", 45)` is invoked exactly once

#### Scenario: Failed connection before Connected does not log usage
- **WHEN** `start()` fails before `VoiceSessionEvent.Connected` is received
- **THEN** no usage duration is recorded

### Requirement: Session transcript collection and finalization readiness
During every live tutoring session, the session controller SHALL collect incoming user and assistant transcript events in chronological order. When a session ends, the controller SHALL track transcript finalization state so callers know whether pending final transcripts are still being received or the transcript is ready for summarization.

#### Scenario: Transcript turns are accumulated during a live session
- **WHEN** the voice session emits user and assistant transcript events during an active session
- **THEN** the session controller appends each non-blank turn with its speaker role to the session transcript state

#### Scenario: Stopping a session waits briefly for pending final transcript before marking ready
- **WHEN** the user stops an active session while a final transcript event is still in flight
- **THEN** the controller exposes a transcript-finalizing state until the final transcript arrives or a short grace timeout elapses, then marks the transcript ready for summarization

#### Scenario: Starting a new session resets prior transcript state
- **WHEN** a new live tutoring session starts
- **THEN** any previous session's captured transcript and summarization state are cleared

### Requirement: Optional previous session context on session start
The session controller SHALL accept an optional previous session summary when starting a session and pass it to system prompt generation.

#### Scenario: Selected previous summary is included in session instructions
- **WHEN** `start()` is invoked with a selected previous session summary
- **THEN** the built `VoiceSessionConfig.systemInstructions` includes that summary after the base and optional additional prompt
