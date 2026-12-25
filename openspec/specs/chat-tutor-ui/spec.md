# chat-tutor-ui Specification

## Purpose

Defines the Compose Multiplatform Chat screen experience, including the pre-session lobby, active bubble conversation layout, audio bubble playback and animated long-press transcript reveal, dual-mode voice and keyboard input, and configurable auto-play.

## Requirements

### Requirement: Pre-session Chat lobby with session toggles and saved session list
Before a Chat session is active, the Chat screen SHALL display controls at the top to toggle **Include vocabulary** and **Save session permanently**, a scrollable list of previously saved sessions underneath (filtered or labeled clearly with title and timestamp, supporting tap to open and delete), and a **New Session** button below the list.

#### Scenario: Lobby displays toggles, previous sessions, and New Session button
- **WHEN** the user opens the Chat tab with no active session
- **THEN** the screen displays the Include vocabulary toggle, Save session permanently toggle, scrollable previous sessions list, and New Session button

#### Scenario: Selecting New Session or a saved session hides lobby controls
- **WHEN** the user taps New Session or selects a previous session from the list
- **THEN** the lobby toggles, previous sessions list, and New Session button disappear and the active chat conversation view with bottom Talk and Keyboard icons is shown

#### Scenario: Chat readiness banner guides unconfigured users to Settings
- **WHEN** Chat settings are incomplete (such as missing OpenRouter API key, agent API key, or required models)
- **THEN** the Chat screen displays a setup-required notice with a button navigating to Settings via an app-shell callback and disables starting a turn until configured

### Requirement: Asymmetric agent and user chat bubbles
Active Chat sessions SHALL display messages in a scrollable conversation list with agent messages aligned to one side (start) and user messages aligned to the opposite side (end). User bubbles SHALL render as either an audio bubble (for voice input) or a text bubble (for keyboard input), and every bubble SHALL display its sent/received timestamp.

#### Scenario: User voice and typed messages render distinct bubble types
- **WHEN** the user sends one voice message and one typed text message
- **THEN** the voice message renders as a user-side audio bubble and the typed message renders as a user-side text bubble with its text and sent timestamp

#### Scenario: Agent reply renders audio bubble with corrections section below divider
- **WHEN** the tutor replies to a user turn
- **THEN** the agent-side bubble displays the audio player above a horizontal divider and the corrections section below the divider

### Requirement: Audio bubble design with play/pause, sound animation, duration, and timestamp
Every audio bubble (both agent and user) SHALL display a play/pause icon button, a sound-wave animation to its right that animates while that clip is playing, and the audio clip length together with the sent/received timestamp underneath.

#### Scenario: Playing an audio bubble animates sound bars and toggles icon
- **WHEN** the user taps Play on an audio bubble
- **THEN** the icon switches to Pause, the sound animation to the right animates during playback, and the icon reverts to Play when paused or finished

### Requirement: Agent bubble corrections or no-corrections indicator
Below the divider in each agent bubble, the system SHALL display bullet-point correction items when the agent returned corrections for the user's last input, or a green check icon with a `"No corrections"` hint when the corrections list is empty.

#### Scenario: Agent bubble renders bullet-point corrections
- **WHEN** an agent response includes one or more correction items
- **THEN** the area below the divider displays each correction as a bullet point

#### Scenario: Agent bubble renders green check for error-free input
- **WHEN** an agent response includes an empty corrections list
- **THEN** the area below the divider displays a green check indicator alongside a "No corrections" hint

### Requirement: Animated transcript expansion on long-press of audio bubbles
Long-pressing any audio bubble (agent or user) SHALL toggle an animated expansion below the bubble revealing the message's transcript text.

#### Scenario: Long-pressing an audio bubble expands its transcript
- **WHEN** the user long-presses an audio bubble whose transcript is collapsed
- **THEN** the transcript text expands smoothly below the bubble

#### Scenario: Long-pressing an expanded audio bubble collapses its transcript
- **WHEN** the user long-presses an audio bubble whose transcript is currently expanded
- **THEN** the transcript collapses smoothly

### Requirement: Dual-mode microphone recording and keyboard text input
At the bottom of an active Chat session, the system SHALL provide both a Talk (microphone) icon and a Keyboard icon. The Talk control SHALL support both tap-to-start/tap-to-stop (with cancel) and press-and-hold (send on release, cancel on drag/cancel), requesting microphone permission if not yet granted. Tapping the Keyboard icon SHALL open a text input bar with a Send button.

#### Scenario: Tap-to-record captures and sends a voice message
- **WHEN** the user taps the Talk icon, speaks, and taps Stop/Send
- **THEN** the recorded clip is sent through the STT -> Agent -> TTS pipeline and appended to the conversation

#### Scenario: Press-and-hold records while held and sends on release
- **WHEN** the user presses and holds the Talk icon, speaks, and releases
- **THEN** recording stops on release and the clip is submitted through the Chat pipeline

#### Scenario: Keyboard input sends a text message
- **WHEN** the user taps the Keyboard icon, enters text, and taps Send
- **THEN** the user text bubble is added and sent to the Agent -> TTS pipeline

### Requirement: Configurable auto-play of incoming agent audio replies
When a new agent audio reply arrives, the Chat screen SHALL automatically play the audio clip if the Chat auto-play setting is enabled (default `true`), and SHALL leave it paused for manual playback if auto-play is disabled.

#### Scenario: Incoming agent reply auto-plays when enabled
- **WHEN** Chat auto-play is enabled and a new agent audio reply arrives
- **THEN** playback of that agent bubble starts automatically

#### Scenario: Incoming agent reply stays idle when auto-play is disabled
- **WHEN** Chat auto-play is disabled and a new agent audio reply arrives
- **THEN** the bubble appears without starting automatic playback

### Requirement: Live Chat session and daily usage header chip
During an active Chat conversation, the Chat screen SHALL display a compact usage chip in the conversation header showing accumulated tokens/units and USD cost for the active session (and today's total), updating live as each turn completes.

#### Scenario: Header usage chip updates after a Chat turn
- **WHEN** a user submits a Chat turn and the STT, Agent, and TTS steps complete
- **THEN** the Chat conversation header chip updates immediately with the added tokens/units and USD cost

### Requirement: Per-reply STT, Agent, and TTS usage breakdown
Each assistant reply in an active Chat session SHALL display a subtle usage and cost caption showing the combined turn cost and per-step breakdown (STT when applicable, Agent tokens, and TTS characters).

#### Scenario: Assistant reply displays per-turn usage caption
- **WHEN** an assistant reply is appended after a voice turn
- **THEN** the assistant bubble displays a compact caption with the turn's USD cost and STT/Agent/TTS usage breakdown

### Requirement: Transient Chat error toast feedback
When a transient Chat operation fails (such as starting or capturing audio recording, executing a voice turn, or sending a text message), the Chat screen SHALL emit an error toast instead of displaying a dismissable inline error card.

#### Scenario: Voice turn or message send failure emits an error toast
- **WHEN** starting recording, capturing audio, running a voice turn, or sending a chat message fails
- **THEN** the system emits an error toast describing the failure and does not render a dismissable inline error card
