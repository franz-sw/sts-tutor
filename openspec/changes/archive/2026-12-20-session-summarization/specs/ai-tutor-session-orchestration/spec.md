# Spec Delta

## ADDED Requirements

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
