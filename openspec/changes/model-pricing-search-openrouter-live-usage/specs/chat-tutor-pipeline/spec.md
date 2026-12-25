# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

### Requirement: Per-step usage and cost capture in Chat pipeline
Each Chat turn SHALL capture and record usage in `UsageRepository` for every executed step: audio duration/tokens and cost for `STT` (voice turns only), prompt/completion tokens and cost for `CHAT_AGENT`, and synthesized character count/cost for `TTS`, returning the per-turn usage breakdown to the Chat UI.

#### Scenario: Voice turn records STT, Agent, and TTS usage
- **WHEN** a user submits a voice turn that completes STT, Agent, and TTS
- **THEN** the orchestrator records usage under `STT`, `CHAT_AGENT`, and `TTS` respectively and attaches the combined turn usage breakdown to the turn result

#### Scenario: Text turn records Agent and TTS usage without STT
- **WHEN** a user submits a typed text turn
- **THEN** the orchestrator records usage under `CHAT_AGENT` and `TTS` only and attaches the turn usage breakdown to the turn result
