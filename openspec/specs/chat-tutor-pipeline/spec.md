# chat-tutor-pipeline Specification

## Purpose

Defines the provider-agnostic speech-to-text, chat agent, and text-to-speech tutoring pipeline for asynchronous voice-message and text conversations, including CEFR-calibrated corrections, dedicated prompts, and vocabulary integration.

## Requirements

### Requirement: Provider-agnostic Chat pipeline abstractions
The Chat domain layer SHALL define provider-agnostic interfaces for speech-to-text transcription, chat agent turn generation, and text-to-speech synthesis without referencing vendor-specific endpoints, payloads, or model catalogs.

#### Scenario: Chat turn runs against provider-agnostic contracts
- **WHEN** a user submits a voice or text turn in a Chat session
- **THEN** the Chat orchestrator delegates to domain STT, Agent, and TTS abstractions without coupling domain or presentation logic to OpenRouter, OpenAI, or xAI protocols

### Requirement: OpenRouter speech-to-text transcription with target language
The system SHALL support transcribing recorded user voice messages through OpenRouter's `/api/v1/audio/transcriptions` endpoint using the configured STT model (`elevenlabs/scribe-v3` or `deepgram/nova-3`) and SHALL pass the user's configured target language ISO code in the `language` request field.

#### Scenario: Voice message is transcribed with target language
- **WHEN** the user sends a recorded voice clip while `targetLanguage` is `hu` and STT model is `elevenlabs/scribe-v3`
- **THEN** the STT adapter posts the base64-encoded audio to OpenRouter `/api/v1/audio/transcriptions` with `model` set to `elevenlabs/scribe-v3` and `language` set to `hu`, and returns the transcribed text

#### Scenario: Typed message bypasses speech-to-text
- **WHEN** the user submits a text message via the keyboard
- **THEN** the pipeline skips the STT step and passes the typed text directly to the Agent LLM

#### Scenario: STT failure surfaces recoverable error without losing input
- **WHEN** the OpenRouter STT request returns an HTTP or network error
- **THEN** the turn fails gracefully with a user-visible error message and does not invoke the Agent LLM or TTS

### Requirement: Dedicated Chat base system prompt and separate additional prompt
The Chat pipeline SHALL build its agent system prompt from a dedicated Chat base system prompt (separate from the Live Tutor system prompt) calibrated to `targetLanguage`, `userLanguage`, and `cefrLevel`, and SHALL append the separate Chat additional system prompt when it is non-blank.

#### Scenario: Chat prompt uses dedicated Chat base and additional prompt
- **WHEN** a Chat turn is sent to the Agent LLM
- **THEN** the system message uses the Chat-specific base prompt and includes the configured Chat additional system prompt rather than the Live Tutor additional system prompt

#### Scenario: Blank Chat additional prompt is omitted cleanly
- **WHEN** the Chat additional system prompt is blank
- **THEN** the system message contains only the Chat base prompt (and optional vocabulary section) without trailing blank sections

### Requirement: Structured JSON agent response with CEFR-calibrated corrections
The Agent LLM SHALL use the configured OpenAI, xAI, or OpenRouter chat model via chat completions and return a structured JSON payload containing the tutor's spoken `reply` in `targetLanguage` and a list of `corrections` for the user's last message. Corrections SHALL be instructed in `userLanguage` for CEFR levels `A1` and `A2`, and in `targetLanguage` for CEFR levels `B1`, `B2`, `C1`, and `C2`.

#### Scenario: A1 or A2 learner receives corrections in native language
- **WHEN** `cefrLevel` is `A1` or `A2` and the user sends a message with grammar or word-choice mistakes
- **THEN** the Chat prompt instructs the Agent LLM to write correction items in `userLanguage` and the parsed response separates `reply` from `corrections`

#### Scenario: B1 or higher learner receives corrections in target language
- **WHEN** `cefrLevel` is `B1`, `B2`, `C1`, or `C2` and the user sends a message with mistakes
- **THEN** the Chat prompt instructs the Agent LLM to write correction items in `targetLanguage` and the parsed response separates `reply` from `corrections`

#### Scenario: Error-free user input returns empty corrections list
- **WHEN** the user's last message has no errors needing correction
- **THEN** the Agent LLM returns an empty `corrections` list alongside the `reply`

#### Scenario: Malformed agent JSON is handled safely
- **WHEN** the Agent LLM returns invalid or unparseable JSON
- **THEN** the pipeline fails the turn with a clear error rather than crashing or sending raw JSON to TTS

### Requirement: OpenRouter text-to-speech synthesis with voice ID and target language
The system SHALL synthesize the agent's `reply` text (excluding corrections) into MP3 audio through OpenRouter's `/api/v1/audio/speech` endpoint using the configured TTS model (`elevenlabs/eleven-flash-v2.5` or `elevenlabs/eleven-v4-turbo`), the configured `voice` ID (defaulting to `polm59PrdXp5lKpce2EG`), and `provider.options.elevenlabs.language_code` set to the target language ISO code.

#### Scenario: Agent reply is synthesized with voice ID and language code
- **WHEN** the Agent LLM returns a `reply` while `targetLanguage` is `hu`, TTS model is `elevenlabs/eleven-v4-turbo`, and voice ID is `polm59PrdXp5lKpce2EG`
- **THEN** the TTS adapter posts to OpenRouter `/api/v1/audio/speech` with `input` set to `reply` only, `voice` set to `polm59PrdXp5lKpce2EG`, `response_format` set to `mp3`, and `provider.options.elevenlabs.language_code` set to `hu`

#### Scenario: TTS failure still surfaces error cleanly
- **WHEN** the OpenRouter TTS request fails with an authentication or network error
- **THEN** the pipeline reports a clear failure state to the Chat UI without crashing

### Requirement: Optional shared vocabulary integration in Chat
When `includeVocabulary` is enabled for the active Chat session, the pipeline SHALL inject active-targeting and due-maintenance words for `targetLanguage` into the Chat system prompt, instruct the agent to report newly encountered unknown words and practiced vocabulary in its structured JSON output, and persist those updates through the shared vocabulary repository.

#### Scenario: Vocabulary enabled injects words and persists updates
- **WHEN** `includeVocabulary` is `true` for the session and the Agent LLM returns `savedVocabulary` or `practicedVocabulary` entries
- **THEN** the system persists new unknown words and logs practice counts in the shared vocabulary store

#### Scenario: Vocabulary disabled omits vocabulary prompt and persistence
- **WHEN** `includeVocabulary` is `false` for the session
- **THEN** the Chat prompt omits tracked vocabulary instructions and does not query or mutate the vocabulary store during the turn

### Requirement: Per-step usage and cost capture in Chat pipeline
Each Chat turn SHALL capture and record usage in `UsageRepository` for every executed step: audio duration/tokens and cost for `STT` (voice turns only), prompt/completion tokens and cost for `CHAT_AGENT`, and synthesized character count/cost for `TTS`, returning the per-turn usage breakdown to the Chat UI.

#### Scenario: Voice turn records STT, Agent, and TTS usage
- **WHEN** a user submits a voice turn that completes STT, Agent, and TTS
- **THEN** the orchestrator records usage under `STT`, `CHAT_AGENT`, and `TTS` respectively and attaches the combined turn usage breakdown to the turn result

#### Scenario: Text turn records Agent and TTS usage without STT
- **WHEN** a user submits a typed text turn
- **THEN** the orchestrator records usage under `CHAT_AGENT` and `TTS` only and attaches the turn usage breakdown to the turn result

### Requirement: Configurable reasoning effort for Chat Agent turns
The Chat pipeline SHALL pass the configured Chat agent reasoning effort to the agent turn generation. The agent provider SHALL send it using the selected provider's wire format (OpenAI and xAI Chat Completions: `reasoning_effort`; OpenRouter Chat Completions: `reasoning: {effort}`) only when the effort is explicit (`Auto` omits it) and supported by the selected provider and model; unsupported combinations SHALL be omitted client-side rather than sent. When an explicit effort is sent, the request SHALL omit the sampling temperature; with `Auto`, today's temperature behavior SHALL be unchanged.

#### Scenario: Explicit effort is sent to OpenAI
- **WHEN** `chatAgentProviderId` is `openai_realtime`, `chatAgentModelName` supports `Low`, the configured Chat agent effort is `Low`, and the user sends a Chat turn
- **THEN** the Chat Completions request contains `reasoning_effort` set to `"low"` and does not contain `temperature`

#### Scenario: Auto preserves current request shape
- **WHEN** the configured Chat agent effort is `Auto` and the user sends a Chat turn
- **THEN** the Chat Completions request contains no reasoning field and keeps the existing sampling temperature

#### Scenario: Unsupported effort is omitted instead of rejected
- **WHEN** `chatAgentProviderId` is `grok_voice`, `chatAgentModelName` is `grok-4.20-non-reasoning`, and the configured Chat agent effort is `High`
- **THEN** the Chat Completions request contains no `reasoning_effort` field and the turn proceeds with the model's fixed behavior
