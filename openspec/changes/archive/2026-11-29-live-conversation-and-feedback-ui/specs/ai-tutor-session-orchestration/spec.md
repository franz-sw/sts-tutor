# Spec Delta

## ADDED Requirements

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
