# Speech-to-Speech (STS) Flow — How Live Tutor Works

> Index of all docs: [README](./README.md) · Project rules: [AGENTS.md](../AGENTS.md)

## 0. Terminology

| Term | What it means |
|---|---|
| **PCM** | Raw digital audio: a sequence of numbers describing a waveform. No file header, no compression. The "wire format" of our whole pipeline. |
| **Tool call** | The model asks *our app* to run a function (e.g. "save this word") and the app's answer feeds back into the conversation. |
| **VAD** | Voice Activity Detection — a small algorithm that decides "is someone talking right now?" Used for turn-taking. |
| **Barge-in** | The user talks over the tutor and the tutor stops immediately. |

## 1. The big picture — what happens when the user speaks

```
 ┌─────────────┐   PCM bytes (mic)    ┌──────────────────┐   WSS text frames    ┌──────────────────────┐
 │   Android   │ ───────────────────▶ │  TutorSession    │ ───────────────────▶ │  xAI Grok Realtime   │
 │  microphone │                      │  Controller      │   (JSON, audio is    │  (cloud voice model) │
 └─────────────┘                      └──────────────────┘    Base64-encoded)   └──────────────────────┘
         ▲                                    │                                                 │
         │  PCM bytes (speaker)               │ tool results / audio deltas                     │ audio deltas
         └────────────────────────────────────┘ ◀───────────────────────────────────────────────┘
```

In words:

1. The phone captures tiny pieces of microphone audio and streams them to a cloud
   model over a WebSocket.
2. The cloud model decides when you stopped speaking (VAD), thinks, and streams
   back audio you play through the speaker.
3. The model can also request **tool calls** — asking the app to save vocabulary or
   show an on-screen correction card — and the app answers those back over the
   same WebSocket.

There is **no intermediate text** the app has to handle: speech-recognition,
reasoning, and speech synthesis all happen inside the provider. The app's job is
moving audio bytes fast, running tool calls, and keeping the UI truthful about
who is speaking.

## 2. Architecture — where the logic lives

STS Tutor keeps vendor specifics out of the core. The rule (from
[AGENTS.md](../AGENTS.md)):

> `domain/` and `presentation/` must **never** import xAI/Grok types or wire
> protocol. The provider-specific code lives only in `data/`.

| Layer | Folder | Job | Examples |
|---|---|---|---|
| Domain | `shared/src/livetutor/domain/` | Provider-agnostic contracts & tutoring logic | [SpeechToSpeechProvider](../shared/src/livetutor/domain/SpeechToSpeechProvider.kt), [TutorSessionController](../shared/src/livetutor/domain/TutorSessionController.kt), [TutorPromptBuilder](../shared/src/livetutor/domain/TutorPromptBuilder.kt), [TutorToolExecutor](../shared/src/livetutor/domain/TutorToolExecutor.kt) |
| Data | `shared/src/livetutor/data/` | The one concrete provider: xAI Grok | [GrokVoiceProvider](../shared/src/livetutor/data/GrokVoiceProvider.kt), [GrokRealtimeSession](../shared/src/livetutor/data/GrokRealtimeSession.kt), [GrokRealtimeProtocol](../shared/src/livetutor/data/GrokRealtimeProtocol.kt), [GrokRealtimeSocket](../shared/src/livetutor/data/GrokRealtimeSocket.kt) |
| Platform | `shared/src@android/livetutor/data/` | Android audio hardware & permission | [AndroidAudioController](../shared/src@android/livetutor/data/AndroidAudioController.kt), [AndroidAudioPermissionChecker](../shared/src@android/livetutor/data/AndroidAudioPermissionChecker.kt) |
| Presentation | `shared/src/livetutor/presentation/` | Compose UI + ViewModel (MVI) | [LiveTutorViewModel](../shared/src/livetutor/presentation/LiveTutorViewModel.kt), [LiveTutorScreen](../shared/src/livetutor/presentation/LiveTutorScreen.kt) |
| DI | `shared/src/livetutor/di/`, `shared/src@android/livetutor/di/` | Wire everything with Koin | [LiveTutorModule](../shared/src/livetutor/di/LiveTutorModule.kt), [AndroidLiveTutorModule](../shared/src@android/livetutor/di/AndroidLiveTutorModule.kt) |


## 3. The three contracts you must understand first

### 3.1 The provider contract — `SpeechToSpeechProvider`

[SpeechToSpeechProvider.kt](../shared/src/livetutor/domain/SpeechToSpeechProvider.kt)
is a tiny interface: an `id`, a `displayName`, the models it supports, and a factory
method `createSession(config)`. It knows nothing about sockets.

### 3.2 The session contract — `RealtimeVoiceSession`

[RealtimeVoiceSession.kt](../shared/src/livetutor/domain/RealtimeVoiceSession.kt) is
the open "phone call" abstraction:

```kotlin
interface RealtimeVoiceSession {
    val events: Flow<VoiceSessionEvent>   // everything the provider tells us, as a stream
    suspend fun connect()
    suspend fun disconnect()
    suspend fun sendAudioChunk(pcmBytes: ByteArray)   // mic → model
    suspend fun submitToolResult(result: ToolCallResult) // tool answer → model
    suspend fun interrupt()                  // "stop talking now"
}
```

**Flow** (from kotlinx-coroutines) = a cold stream of values over time. The session
pushes events; whoever collects `events` reacts. This decouples the caller from
*sockets, threads, and providers*.

### 3.3 The event vocabulary — `VoiceSessionEvent`

[VoiceSessionEvent.kt](../shared/src/livetutor/domain/VoiceSessionEvent.kt) is the
complete list of things a provider can say:

- `Connected` / `Disconnected` — connection lifecycle
- `AudioOutputChunk(pcmBytes)` — a piece of tutor speech to play
- `UserSpeechStarted` / `UserSpeechStopped` — server VAD decisions (this is how
  the app knows *you* are talking)
- `AssistantSpeakingStateChanged(isSpeaking)` — tutor is/isn't talking
- `ToolCallRequested(request)` — the model wants to run a tool
- `Error(message, isRecoverable)` — recoverable errors just show a message;
  fatal ones end the session

Everything in the session controller is a `when (event)` on this list — see
[handleSessionEvent in TutorSessionController.kt](../shared/src/livetutor/domain/TutorSessionController.kt).

## 4. The WebSocket layer (vendor-specific, in `data/` only)

### 4.1 Opening the socket

[GrokRealtimeSocket.kt](../shared/src/livetutor/data/GrokRealtimeSocket.kt) owns the
raw connection:

- Endpoint: `wss://api.x.ai/v1/realtime` (constant `GROK_REALTIME_ENDPOINT`)
- Model is chosen by URL query: `?model=grok-voice-3.0` (or `-latest` — see
  [GrokVoiceProvider.kt](../shared/src/livetutor/data/GrokVoiceProvider.kt))
- Auth: `Authorization: Bearer <BYOK API key>` header (the user's own key from settings)
- Transport: Ktor `HttpClient` + `WebSockets` plugin + OkHttp engine (wired in
  [LiveTutorModule.kt](../shared/src/livetutor/di/LiveTutorModule.kt) and
  [AndroidLiveTutorModule.kt](../shared/src@android/livetutor/di/AndroidLiveTutorModule.kt))

The socket exposes just two primitives: `incomingTextFrames: Flow<String>` and
`sendText(text)`. It also reads incoming *binary* frames and decodes them as UTF-8
text. In practice the Grok API speaks JSON text frames, so everything looks like
strings at this layer.

> **Beginner note on `wss://`:** the `s` means TLS-encrypted, like `https`. The
> WebSocket *upgrade* handshake happens once when the socket opens (HTTP `101
> Switching Protocols`); after that, frames flow freely in both directions.

### 4.2 The wire protocol — JSON messages both ways

[GrokRealtimeProtocol.kt](../shared/src/livetutor/data/GrokRealtimeProtocol.kt) is
the dictionary. Client → server messages:

| Message | When it is sent | What it does |
|---|---|---|
| `session.update` | Once, right after connecting | Sets instructions (system prompt), voice, audio formats, turn detection, tools, language hint. Built by `VoiceSessionConfig.toGrokSessionUpdateEvent()`. |
| `input_audio_buffer.append` | For every mic chunk | Sends `audio` = Base64 of the raw PCM bytes. |
| `conversation.item.create` + `response.create` | After a tool call | Returns the tool result to the model and asks it to continue generating. |
| `response.cancel` | On barge-in / interrupt | Tells the server to stop generating audio. |

Server → client messages (parsed by `parseGrokServerEvent`):

| `type` | Meaning | Translated to |
|---|---|---|
| `response.output_audio.delta` / `response.audio.delta` | A piece of tutor speech audio (Base64) | `AudioOutputChunk` |
| `response.output_audio.done` / `response.audio.done`, `response.done` | Tutor finished this reply | `AssistantSpeakingStateChanged(false)` |
| `input_audio_buffer.speech_started` / `speech_stopped` | Server VAD heard/ended your speech | `UserSpeechStarted` / `UserSpeechStopped` |
| `response.function_call_arguments.done` | The model requested a tool | `ToolCallRequested` |
| `error` | Provider-side failure | `Error` (auth errors are fatal, others recoverable) |

**Unknown message types are ignored** (`GrokServerEvent.Unknown` → no-op), so the
app survives provider protocol additions.

### 4.3 Key protocol decisions worth knowing

- **Audio format `pcm16`** — 16-bit PCM both ways (mapped from
  [AudioFormat.kt](../shared/src/livetutor/domain/AudioFormat.kt), see §6).
- **Server VAD** — turn detection is `server_vad`, so *the server* decides when
  speech starts/stops. The client never guesses. That's why `UserSpeechStarted` /
  `UserSpeechStopped` come *from the socket*.
- **Language hint** — `audio.input.transcription.language_hint` biases recognition
  toward the target language. Because xAI wants BCP-47 tags (`es-ES`, not `es`),
  the mapper `toGrokLanguageHint()` normalizes settings values (also accepts
  display names like "Spanish"). Blank/invalid values are dropped so the server
  falls back to auto-detection instead of failing.
- **Base64 overhead** — audio is binary but JSON is text, so PCM bytes are
  Base64-encoded. That inflates size by ~33%. It's a protocol constraint, not a bug.
- **Two-step tool result** — tool results need *two* messages: first
  `conversation.item.create` with the `function_call_output`, then `response.create`
  to resume generation. Sent back-to-back under a mutex in
  `submitToolResult` (see [GrokRealtimeSession.kt](../shared/src/livetutor/data/GrokRealtimeSession.kt)).

## 5. The session lifecycle, step by step

All orchestration lives in
[TutorSessionController.kt](../shared/src/livetutor/domain/TutorSessionController.kt).
It is the conductor: it talks to settings, vocabulary, the provider, and the audio
controller — none of which talk to each other directly.

### 5.1 Start — five prerequisites before any audio moves

```mermaid
sequenceDiagram
    participant U as User
    participant S as LiveTutorScreen
    participant VM as LiveTutorViewModel
    participant C as TutorSessionController
    participant P as GrokRealtimeSession
    participant A as AndroidAudioController
    participant W as Grok WSS socket

    U->>S: Tap "Start Session"
    S->>VM: LiveTutorAction.StartSession
    alt mic permission not granted
        S->>S: rememberAudioPermissionRequester<br/>asks for RECORD_AUDIO
    else permission granted
        VM->>C: start()
        C->>C: load settings (TutorSettingsPort)
        C->>C: validate: language, user language,<br/>provider, model, API key present
        C->>C: load session vocabulary<br/>(active + maintenance words)
        C->>C: TutorPromptBuilder.build(settings, vocab)
        C->>C: providerRegistry.getProvider(providerId)
        C->>P: createSession(VoiceSessionConfig)
        C->>C: launch event collector + mic pump
        C->>A: audioController.start()
        C->>P: connect()
        P->>W: GET wss://api.x.ai/v1/realtime?model=...<br/>Authorization: Bearer key
        W-->>P: 101 Switching Protocols
        P->>W: session.update (instructions, tools, VAD, language)
        P-->>C: VoiceSessionEvent.Connected
        C-->>VM: uiState ← CONNECTED
    end
```

Two things to notice:

1. **Validation fails fast and locally.** If the API key or languages are missing,
   the controller sets `TutorConnectionState.ERROR` *before* opening any socket
   ([validateSettings](../shared/src/livetutor/domain/TutorSessionController.kt)).
2. **Collectors start before `connect()`.** The event collector and the mic pump
   are launched first, so no early event or mic chunk is lost.

### 5.2 Steady state — the audio round-trip

```mermaid
sequenceDiagram
    participant M as Microphone
    participant A as AndroidAudioController
    participant C as TutorSessionController
    participant P as GrokRealtimeSession
    participant S as Grok server (xAI)
    participant Sp as Speaker

    Note over M,Sp: User speaks
    M->>A: AudioRecord.read() loop (960-byte frames)
    A->>C: capturedChunks: ByteArray
    C->>P: sendAudioChunk(pcmBytes)
    P->>S: input_audio_buffer.append (Base64)
    S-->>P: input_audio_buffer.speech_started
    P-->>C: UserSpeechStarted
    C->>C: flushPlayback() + UI: isUserSpeaking = true
    Note over S: User stops speaking (server VAD)
    S-->>P: input_audio_buffer.speech_stopped
    P-->>C: UserSpeechStopped
    S-->>P: response.output_audio.delta (Base64)
    P-->>C: AudioOutputChunk(pcmBytes)
    C->>A: playAudioChunk(pcmBytes)
    Note over A,Sp: AudioTrack queue → speaker
    S-->>P: response.output_audio.done
    P-->>C: AssistantSpeakingStateChanged(false)
```

The flow is a loop of small hops, each implemented in exactly one place:

- **Capture:** AudioRecord read loop → `capturedChunks` Flow
  ([AndroidAudioController.kt](../shared/src@android/livetutor/data/AndroidAudioController.kt))
- **Pump:** controller collects `capturedChunks` and forwards to the session, but
  only while **not muted** ([TutorSessionController.kt](../shared/src/livetutor/domain/TutorSessionController.kt), mic-pump coroutine)
- **Send:** Base64-encode → `input_audio_buffer.append`
  ([GrokRealtimeSession.kt](../shared/src/livetutor/data/GrokRealtimeSession.kt))
- **Receive:** parse JSON → translate to `VoiceSessionEvent`s → controller reacts
  (playback, UI flags, barge-in, tool execution) in `handleSessionEvent`

`AudioOutputChunk` is the only event that plays audio. `UserSpeechStarted` flushes
the playback queue and sets `isUserSpeaking`, which the UI maps to the pulsing
"YOU" state (see [LiveTutorViewModel.kt](../shared/src/livetutor/presentation/LiveTutorViewModel.kt),
`mapVoiceVisualState`).

### 5.3 Barge-in — how the tutor stops talking when you interrupt

If the server reports `speech_started` *while* audio is still streaming back,
[GrokRealtimeSession.kt](../shared/src/livetutor/data/GrokRealtimeSession.kt)
sends `response.cancel`, flips `isAssistantSpeaking` off, and emits
`UserSpeechStarted`. The controller then drains the playback queue
(`flushPlayback` in [AndroidAudioController.kt](../shared/src@android/livetutor/data/AndroidAudioController.kt))
so already-queued audio doesn't keep playing. The user-facing **"Stop Speaking"**
button calls `interruptAssistant()`, which does the same two things on demand
(flush local queue + `interrupt()` → `response.cancel`).

### 5.4 Tool calls — the model asks, the app answers

Tools are how the model affects the app's data. The full loop:

```mermaid
sequenceDiagram
    participant Ai as Grok model
    participant C as TutorSessionController
    participant E as TutorToolExecutor
    participant V as Vocabulary DB
    participant UI as LiveTutorUiState

    Ai-->>C: ToolCallRequested (name + args JSON)
    C->>E: execute(request, settings, callbacks)
    alt save_unknown_vocabulary
        E->>V: addUnknownWord(term, explanation, languages)
        V-->>E: saved entry
        E-->>C: ToolCallResult {status: saved, ...}
        C->>UI: VocabularyActivityNotification
    else log_vocabulary_practice
        E->>V: recordPracticeByTerm(term, contextNote)
        E-->>C: ToolCallResult {status: active_targeting | moved_to_maintenance}
        C->>UI: VocabularyActivityNotification
    else report_minor_issue
        E-->>C: ToolCallResult {status: ok}
        C->>UI: MinorIssueFeedback
    end
    C->>Ai: submitToolResult (conversation.item.create + response.create)
```

The three tools are declared in [TutorTools.kt](../shared/src/livetutor/domain/TutorTools.kt)
as JSON schemas, executed in [TutorToolExecutor.kt](../shared/src/livetutor/domain/TutorToolExecutor.kt),
and handed to the provider inside `VoiceSessionConfig.tools`:

| Tool | What triggers it | What the app does | What the user sees |
|---|---|---|---|
| `save_unknown_vocabulary` | User hits an unknown word | Persist it via `TutorVocabularyPort` → SQLite | Transient banner "Saved word: …" |
| `log_vocabulary_practice` | User practices a tracked word | Log the exposure; at 3 exposures the word moves to spaced maintenance | Banner "Practiced: … (n/3)" or "Mastered: …" |
| `report_minor_issue` | Tutor silently notices a small slip | No DB write; just emit UI state | A non-intrusive card: what was wrong, the fix, explanation in the user's native language |

Why tools instead of the model "just remembering"? Because a cloud model has no
memory between sessions. **The app is the memory** — vocabulary lives in a local
SQLite database, and tool calls are the only way the model can read/write it.

### 5.5 Stop / teardown

`stop()` (and `Disconnected` / fatal-error paths) run the same teardown
([teardownResources](../shared/src/livetutor/domain/TutorSessionController.kt)):

1. Cancel the session coroutines
2. Record elapsed session time to daily usage (via `TutorUsagePort`)
3. `disconnect()` the session (close the WSS socket), `stop()` the audio controller

Keep the invariant: **teardown is idempotent, runs in `NonCancellable` context, and
releases everything even if the socket is already dead.** The `GrokRealtimeSession`
disconnect path mirrors this — it cancels its scope, closes the socket, and emits
`Disconnected` only if it was actually connected.

**Known limitation:** there is **no automatic reconnect**. A dropped WebSocket ends
the session and the user retries. This is deliberate for v1 (backoff/queueing
would be the next step), and it's worth knowing before you go debugging "why did
my session just end."

## 6. Audio handling — the part newcomers get wrong

### 6.1 What "audio" actually is here: PCM bytes

This app never deals with audio *files* (.mp3/.wav). It deals with `ByteArray`
chunks of **raw PCM** — think of 24,000 tiny numbers per second (24 kHz), one
channel (mono), 2 bytes per sample (16-bit). That's the default
[AudioFormat.kt](../shared/src/livetutor/domain/AudioFormat.kt):

- `sampleRateHz = 24_000`, `channels = 1` (mono), `encoding = PCM_16BIT`

**Why 24 kHz?** It's the provider's expected rate (passed as `pcm16` in
`session.update`). Speech intelligibility needs far less than music's 44.1 kHz,
and 24 kHz keeps bandwidth down.

**Frame math (memorize this one):** at 24 kHz / 16-bit / mono, one second of audio
is `24_000 × 2 = 48_000` bytes. The Android controller reads in frames of
**960 bytes = 20 ms of audio** ([AndroidAudioController.kt](../shared/src@android/livetutor/data/AndroidAudioController.kt)).
That's the "currency" of the mic pump and the playback queue.

> **Beginner traps:**
> - PCM has no header/metadata — every chunk is meaningless without knowing the
>   format (rate/channels/encoding). That's why `AudioFormat` is passed alongside
>   everything, and why `AudioFormat.toGrokFormatString()` maps it to `"pcm16"`.
> - Audio is *time-ordered*: chunks must arrive and play in order, with no big
>   pauses. Buffers and drop policies matter (see §6.4).
> - Sample rate mismatch = wrong pitch/speed. Never assume 44.1 kHz here.

### 6.2 Capture (Android): `AudioRecord`

[AndroidAudioController.kt](../shared/src@android/livetutor/data/AndroidAudioController.kt)
builds an `AudioRecord` with:

- `AudioSource.VOICE_COMMUNICATION` (echo-cancellation-friendly input, not `MIC`)
- The shared `AudioFormat` (24 kHz mono, PCM16)
- **AcousticEchoCanceler + NoiseSuppressor** attached to the audio session —
  without the AEC, the speaker output loops back into the mic and the model hears itself
- Buffer sized at least 2× the 960-byte frame, then a coroutine loop:
  `record.read()` → `capturedChunks.tryEmit(...)` (only when not muted)

`start()` first checks `AudioPermissionChecker` and throws
`AudioPermissionDeniedException` if the mic isn't granted, so the controller can
never record without permission.

### 6.3 Playback: `AudioTrack`

Playback uses `AudioTrack` in `MODE_STREAM` (not static) with
`USAGE_VOICE_COMMUNICATION` + `CONTENT_TYPE_SPEECH`, low-latency performance mode
on Android O+, and a queue:

- `playAudioChunk()` → `playbackChannel.trySend(chunk)`
- A second coroutine writes queued chunks to the track in order, guarded by
  `playbackLock` and a `PLAYSTATE_PLAYING` check

`flushPlayback()` drains the channel *and* calls `pause() → flush() → play()` on the
track — this is what makes barge-in feel instant.

### 6.4 Concurrency & drop policies — read this before touching buffers

Audio code lives or dies by its coroutine/flow plumbing. The current setup:

- **Capture flow:** `MutableSharedFlow` with `extraBufferCapacity = 64`,
  `onBufferOverflow = DROP_OLDEST`. If the network stalls, old mic chunks are
  dropped rather than letting latency grow unboundedly (stale audio is worse than
  missing audio).
- **Event flow:** `MutableSharedFlow` with `extraBufferCapacity = 64` /
  `DROP_OLDEST` in [GrokRealtimeSession.kt](../shared/src/livetutor/data/GrokRealtimeSession.kt) —
  same rationale for audio deltas.
- **Playback:** `Channel<ByteArray>(UNLIMITED)` — playback is *never* dropped;
  instead `flushPlayback` explicitly discards on barge-in.
- **Sends to the socket** are serialized with a `Mutex` (`sendMutex`), and the
  session lifecycle with `lifecycleMutex`. Audio is bursty; unsynchronized socket
  sends would interleave/corrupt frames.

**Rule of thumb for future changes:** if you add a buffer, ask "what happens when
it's full?" — for mic capture and event streams the answer is *drop oldest*;
for playback the answer is *queue and flush on interrupt*.

## 7. The tutor brain — prompt, tools, and vocabulary reinforcement

### 7.1 The system prompt is assembled in code

There is no hand-written prompt file. [TutorPromptBuilder.kt](../shared/src/livetutor/domain/TutorPromptBuilder.kt)
glues together:

1. Target language + user (native) language
2. CEFR level and its calibration guidelines (`A1`–`C2`, normalized to `B1` if unknown)
3. Conversation rules: stay in target language, one follow-up question at a time
4. Error-correction policy: **major errors → fix verbally; minor errors → silent
   `report_minor_issue` tool call**, never interrupt
5. Vocabulary section: which words to weave in, with practice counts/progress, and
   an instruction to call `log_vocabulary_practice` when the user uses them

This is sent as `instructions` in `session.update` (see §4.2). Changing tutor
behavior usually means editing this builder — not the socket or audio code.

### 7.2 Vocabulary reinforcement (the 3× rule)

[VocabularyReinforcementEngine.kt](../shared/src/vocabulary/domain/VocabularyReinforcementEngine.kt)
implements the product rule from [AGENTS.md](../AGENTS.md):

- A new unknown word starts at `practiceCount = 0`, status `ACTIVE_TARGETING`.
- Each logged practice increments the count and appends a timestamped log row.
- **At 3 exposures**, the word moves to `MAINTENANCE` and gets spaced reviews:
  intervals **3 → 7 → 14 → 30 days** (`MAINTENANCE_INTERVALS_DAYS`).
- In maintenance, each practice pushes the next review further out (spaced repetition).

The engine is pure logic (no I/O); [VocabularyRepositoryImpl.kt](../shared/src/vocabulary/data/VocabularyRepositoryImpl.kt)
persists its results via `VocabularyDao`. Each session start, the controller asks
for `getSessionVocabulary()` (active words + due maintenance words) and injects
them into the prompt — so the model *knows* what to teach before the user speaks.

## 8. UI & permission flow (the client side)

### 8.1 Permission first, session second

Android requires `RECORD_AUDIO` at runtime. The flow in
[LiveTutorScreen.kt](../shared/src/livetutor/presentation/LiveTutorScreen.kt) +
[AudioPermissionRequester.kt](../shared/src@android/livetutor/presentation/AudioPermissionRequester.kt):

1. User taps Start → `LiveTutorRoot` checks `permissionRequester.state`
2. Not granted → `requestPermission()` launches the system dialog
3. Result callbacks as `AudioPermissionResult` to
   [LiveTutorViewModel.kt](../shared/src/livetutor/presentation/LiveTutorViewModel.kt) —
   granted starts the session; denied shows an error banner; "permanently denied"
   (user checked *Don't ask again*, detected via
   `shouldShowRequestPermissionRationale`) tells them to go to app settings

Note the layering: domain defines `AudioPermissionState`/`AudioPermissionChecker`
([AudioPermission.kt](../shared/src/livetutor/domain/AudioPermission.kt)), Android
implements both the checker and the Compose requester, the ViewModel only sees
states. `expect/actual` keeps `src@android` the only place with Android APIs.

### 8.2 What the UI shows during a session

[LiveTutorViewModel.kt](../shared/src/livetutor/presentation/LiveTutorViewModel.kt)
combines the controller's `uiState` with settings + daily usage into one
`LiveTutorUiState` (see [LiveTutorUiState.kt](../shared/src/livetutor/presentation/LiveTutorUiState.kt)):

| `VoiceVisualState` | Trigger | What the user sees |
|---|---|---|
| `Idle` / `Connecting` | Disconnected / initial connect | "READY" / spinner |
| `Listening` | Connected, nobody speaking | Pulsing "MIC ON" / "MUTED" |
| `UserSpeaking` | `UserSpeechStarted` | "YOU" (primary color) |
| `TutorSpeaking` | `AssistantSpeakingStateChanged(true)` | "TUTOR" + "Stop Speaking" button |
| `Error` | `ERROR` state or fatal `VoiceSessionEvent.Error` | Error text + "Retry" |

Two extras, both *non-intrusive* (they never interrupt audio):

- **Minor feedback feed** — `MinorIssueFeedback` cards (strikethrough wrong →
  corrected → explanation in native language), newest first, dismissible.
- **Vocabulary banner** — one at a time, auto-dismisses after 3.5 s
  (`DEFAULT_BANNER_AUTO_DISMISS_DELAY_MS`).

Settings gating: if languages/model/key aren't configured, the screen shows a
setup card linking to Settings instead of a Start button
(`isConfiguredForSession()`).

## 9. End-to-end mental model (pin this)

```
TAP START ─▶ check permission ─▶ load settings + vocabulary ─▶ build prompt
    ─▶ open WSS ─▶ session.update ─▶ start mic ─▶ CONNECTED

LOOP (until stop/disconnect):
    mic PCM ─▶ Base64 ─▶ WSS ─▶ server VAD ─▶ (reply PCM ─▶ speaker)
                                         └─▶ tool call ─▶ app executes ─▶ result ─▶ WSS

STOP ─▶ cancel coroutines ─▶ log usage seconds ─▶ close socket ─▶ stop mic
```

If you're debugging, find which hop is broken: no mic chunks? Check the permission
and `capturedChunks`. Chunks sent but no reply? Check the socket and `session.update`.
Reply arrives but silent? Check `playAudioChunk` and the playback channel. Tool feels
ignored? Check `TutorToolExecutor` and whether the result went back via
`submitToolResult`.

## 10. Glossary

| Term | Meaning |
|---|---|
| `pcm16` | 16-bit PCM audio format name used in the Grok protocol |
| `session.update` | First message after connecting; configures the model for this session |
| `call_id` | Correlation ID tying a tool request to its result |
| `maintenance` | Spaced-repetition phase after 3 exposures |
| `barge-in` | User interrupts the tutor mid-reply |
| `DROP_OLDEST` | Flow buffer policy: when full, discard the oldest queued value |
| `BYOK` | "Bring your own key" — the user supplies their own provider API key |

## 11. File index — where to read next

**Domain (vendor-free — start here):**

- [SpeechToSpeechProvider](../shared/src/livetutor/domain/SpeechToSpeechProvider.kt) · [RealtimeVoiceSession](../shared/src/livetutor/domain/RealtimeVoiceSession.kt) · [VoiceSessionConfig](../shared/src/livetutor/domain/VoiceSessionConfig.kt) · [VoiceSessionEvent](../shared/src/livetutor/domain/VoiceSessionEvent.kt) · [ProviderRegistry](../shared/src/livetutor/domain/ProviderRegistry.kt)
- [TutorSessionController](../shared/src/livetutor/domain/TutorSessionController.kt) (orchestrator) · [TutorPromptBuilder](../shared/src/livetutor/domain/TutorPromptBuilder.kt) (system prompt) · [TutorTools](../shared/src/livetutor/domain/TutorTools.kt) · [TutorToolExecutor](../shared/src/livetutor/domain/TutorToolExecutor.kt) · [ToolModels](../shared/src/livetutor/domain/ToolModels.kt) · [TutorPorts](../shared/src/livetutor/domain/TutorPorts.kt) · [TutorSessionUiState](../shared/src/livetutor/domain/TutorSessionUiState.kt)
- [AudioController](../shared/src/livetutor/domain/AudioController.kt) · [AudioFormat](../shared/src/livetutor/domain/AudioFormat.kt) · [AudioPermission](../shared/src/livetutor/domain/AudioPermission.kt)
- [VocabularyReinforcementEngine](../shared/src/vocabulary/domain/VocabularyReinforcementEngine.kt) (3× → maintenance rules)

**Data (the only vendor-specific code):**

- [GrokVoiceProvider](../shared/src/livetutor/data/GrokVoiceProvider.kt) · [GrokRealtimeSession](../shared/src/livetutor/data/GrokRealtimeSession.kt) · [GrokRealtimeProtocol](../shared/src/livetutor/data/GrokRealtimeProtocol.kt) · [GrokRealtimeSocket](../shared/src/livetutor/data/GrokRealtimeSocket.kt)
- [VocabularyRepositoryImpl](../shared/src/vocabulary/data/VocabularyRepositoryImpl.kt)

**Platform / UI / wiring:**

- [AndroidAudioController](../shared/src@android/livetutor/data/AndroidAudioController.kt) · [AndroidAudioPermissionChecker](../shared/src@android/livetutor/data/AndroidAudioPermissionChecker.kt) · [AudioPermissionRequester (actual)](../shared/src@android/livetutor/presentation/AudioPermissionRequester.kt)
- [LiveTutorViewModel](../shared/src/livetutor/presentation/LiveTutorViewModel.kt) · [LiveTutorScreen](../shared/src/livetutor/presentation/LiveTutorScreen.kt) · [LiveTutorUiState + VoiceVisualState](../shared/src/livetutor/presentation/LiveTutorUiState.kt) · [LiveTutorAction](../shared/src/livetutor/presentation/LiveTutorAction.kt) · [AudioPermissionRequester (expect)](../shared/src/livetutor/presentation/AudioPermissionRequester.kt)
- [LiveTutorModule](../shared/src/livetutor/di/LiveTutorModule.kt) · [AndroidLiveTutorModule](../shared/src@android/livetutor/di/AndroidLiveTutorModule.kt)
