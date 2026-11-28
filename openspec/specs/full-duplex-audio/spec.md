# full-duplex-audio Specification

## Purpose

Defines the Kotlin Multiplatform `AudioController` contract for full-duplex PCM audio capture and playback, its Android `AudioRecord`/`AudioTrack` implementation with hardware acoustic echo cancellation and noise suppression, and `RECORD_AUDIO` runtime permission handling.

## Requirements

### Requirement: KMP full-duplex audio controller contract
The system SHALL define a platform-agnostic `AudioController` interface in `shared/src/` supporting starting/stopping PCM microphone capture as a `Flow<ByteArray>`, muting/unmuting capture, enqueueing/playing incoming PCM audio chunks, and flushing queued playback audio immediately on interruption.

#### Scenario: Starting capture and muting microphone input
- **WHEN** a caller starts capture on `AudioController` and subsequently toggles mute to `true`
- **THEN** the controller suppresses or zeroes outgoing microphone PCM frames without tearing down the audio session, and resumes forwarding frames when unmuted

#### Scenario: Flushing playback buffer on barge-in interruption
- **WHEN** `flushPlayback()` is called while assistant PCM audio is buffered or playing
- **THEN** the controller immediately discards queued playback audio and stops active speaker output so the user is not talked over

#### Scenario: Releasing audio resources on stop
- **WHEN** `stop()` is called on `AudioController`
- **THEN** both capture and playback pipelines stop cleanly and release underlying hardware audio resources

### Requirement: Android low-latency full-duplex audio pipeline
The system SHALL implement `AudioController` on Android (`shared/src@android/`) using `AudioRecord` configured with `MediaRecorder.AudioSource.VOICE_COMMUNICATION` and `AudioTrack` in low-latency streaming mode, enabling hardware `AcousticEchoCanceler` and `NoiseSuppressor` when supported by the device.

#### Scenario: Initializing hardware echo cancellation and noise suppression
- **WHEN** Android `AudioController` initializes `AudioRecord` with `VOICE_COMMUNICATION` on a device where `AcousticEchoCanceler.isAvailable()` or `NoiseSuppressor.isAvailable()` is true
- **THEN** the controller attaches and enables those effects for the `AudioRecord` audio session ID, and gracefully continues without failing if either effect is unavailable

#### Scenario: Streaming PCM playback with instant flush
- **WHEN** incoming PCM chunks are passed to `playAudioChunk(ByteArray)` and `flushPlayback()` is invoked
- **THEN** `AudioTrack` plays chunks in `MODE_STREAM` with low-latency attributes and immediately pauses, flushes, and resets its buffer on `flushPlayback()`

### Requirement: Android microphone runtime permission handling
The system SHALL declare `android.permission.RECORD_AUDIO` in `AndroidManifest.xml` and provide a clean permission-check and runtime request flow from `androidApp/` / `shared/src@android/` before starting audio capture.

#### Scenario: Starting capture without RECORD_AUDIO permission
- **WHEN** `startCapture()` is invoked on Android while `RECORD_AUDIO` permission is not granted
- **THEN** the controller reports a permission-required error/state rather than throwing an unhandled `SecurityException`

#### Scenario: Requesting and granting RECORD_AUDIO permission in the app shell
- **WHEN** the UI requests microphone permission via the platform permission handler and the user grants `RECORD_AUDIO`
- **THEN** the permission state updates to granted so audio capture can proceed
