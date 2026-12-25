# Spec Delta

## ADDED Requirements

### Requirement: Transient Chat error toast feedback
When a transient Chat operation fails (such as starting or capturing audio recording, executing a voice turn, or sending a text message), the Chat screen SHALL emit an error toast instead of displaying a dismissable inline error card.

#### Scenario: Voice turn or message send failure emits an error toast
- **WHEN** starting recording, capturing audio, running a voice turn, or sending a chat message fails
- **THEN** the system emits an error toast describing the failure and does not render a dismissable inline error card
