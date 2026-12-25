# chat-tutor-sessions Specification

## Purpose

Defines local persistence for permanently saved Chat sessions and messages, app-private storage and lifecycle cleanup of voice-message audio files, and discrete audio clip recording and playback on Android.

## Requirements

### Requirement: Local persistence for permanently saved Chat sessions
The system SHALL persist Chat sessions and their ordered messages in a local Room database when the user starts a session with `savePermanently` enabled, storing session metadata (id, title, target language, include-vocabulary flag, created/updated timestamps) and message records (role, input type, text/transcript, corrections list, audio file path, audio duration, and timestamp).

#### Scenario: Permanent session and messages survive app restart
- **WHEN** the user completes one or more turns in a session created with `savePermanently` enabled and restarts the application
- **THEN** the session appears in the Chat lobby's previous sessions list and reopening it restores all messages, corrections, and playable audio clips

#### Scenario: Ephemeral session is not persisted to the database
- **WHEN** the user starts a session with `savePermanently` disabled, exchanges messages, and leaves the session
- **THEN** no session record is stored in the database and the session does not appear in the previous sessions list

### Requirement: Automatic session title from first message snippet
The system SHALL automatically generate a saved session's display title from a truncated, whitespace-normalized snippet of the first user message (spoken transcript or typed text) in that session.

#### Scenario: First user message sets the saved session title
- **WHEN** the user sends their first message in a permanent session (by voice or keyboard)
- **THEN** the saved session's title is updated to a concise snippet of that message's text and shown in the lobby list

### Requirement: App-private audio file storage and lifecycle cleanup
The system SHALL store recorded user voice clips and synthesized agent MP3 clips in app-private storage. Permanent sessions SHALL retain their audio files until the session is deleted, while ephemeral sessions SHALL delete temporary audio files when the session is closed or cleared.

#### Scenario: Deleting a saved session removes database rows and audio files
- **WHEN** the user deletes a previously saved Chat session from the lobby
- **THEN** the session record, its messages, and all associated local audio files are removed

#### Scenario: Closing an ephemeral session cleans up temporary audio
- **WHEN** the user exits a session created with `savePermanently` disabled
- **THEN** all temporary user and agent audio files created during that session are deleted from storage

### Requirement: Discrete audio clip recording and playback on Android
The system SHALL provide a platform-agnostic Chat audio recorder and player contract with an Android implementation capable of recording discrete user voice clips (reporting duration and audio bytes/file path), canceling an in-progress recording without saving, and playing/pausing local audio files with real-time playback progress and completion callbacks.

#### Scenario: Recording captures audio clip and duration
- **WHEN** the user records a voice message and stops recording
- **THEN** the recorder produces a playable audio file with its measured duration in milliseconds

#### Scenario: Canceling recording discards audio
- **WHEN** the user cancels an active recording
- **THEN** recording stops immediately and any partial audio file is discarded

#### Scenario: Playback toggles play/pause and ensures single active clip
- **WHEN** the user starts playing a message bubble while another message bubble is currently playing
- **THEN** the previously playing clip stops and the newly selected clip plays from its current or starting position

### Requirement: Target-language-filtered observation and bulk deletion of Chat sessions
The Chat session repository SHALL support observing saved sessions filtered by `targetLanguage` (ordered most-recently-updated first) and deleting all saved sessions and their associated local audio files for a given `targetLanguage`.

#### Scenario: Observing sessions by target language excludes other languages
- **WHEN** saved sessions exist for `de` and `fr` and the caller observes sessions for `de`
- **THEN** only `de` sessions are emitted, ordered by `updatedAtEpochMs` descending

#### Scenario: Bulk deletion removes sessions and audio files only for the target language
- **WHEN** saved sessions with audio files exist for `de` and `fr` and bulk deletion is invoked for `de`
- **THEN** all `de` sessions, their messages, and their audio files are deleted while `fr` sessions and audio files remain intact
