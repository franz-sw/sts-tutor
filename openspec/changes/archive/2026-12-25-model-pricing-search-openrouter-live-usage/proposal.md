# Proposal

## Why

Users currently have no visibility into AI model pricing or actual spend across Live Tutor, Live Summarization, and Chat, and are locked into small hardcoded model lists that cannot be searched or extended with custom models. Furthermore, OpenRouter is already configured for Chat STT/TTS, but cannot yet be used as a Live Tutor, Live Summarization, or Chat Agent provider.

## What Changes

- **Hybrid Model Pricing & Catalog**: Introduce a unified model catalog with per-model pricing metadata (per-token, per-audio-token, per-minute, or per-character). OpenRouter models fetch and cache live pricing from `GET /api/v1/models`; built-in xAI and OpenAI models use a bundled rate table; custom models support optional user-entered rates.
- **Model Search & Custom Models**: Upgrade all five model pickers in `Settings -> Setup` (Live Voice, Live Summarization, Chat STT, Chat TTS, Chat Agent) to display current model pricing, search models by provider (OpenRouter `/api/v1/models` with modality filtering, OpenAI/xAI `/v1/models` when keyed), and add/manage custom model IDs with optional rates.
- **OpenRouter for Live Tutor, Summarization & Chat Agent**:
  - Add an `openrouter` `SpeechToSpeechProvider` connecting to `wss://openrouter.ai/api/alpha/realtime` using the existing OpenRouter BYOK key, supporting `openai/gpt-realtime-2.1`, `openai/gpt-realtime-2.1-mini`, and `x-ai/grok-voice` initially (plus searched/custom realtime models).
  - Support `openrouter` in `OpenAiCompatibleSessionSummarizer` and `OpenAiCompatibleChatAgentProvider` via `https://openrouter.ai/api/v1/chat/completions`.
- **Category-Scoped Usage & Cost Tracking**: Extend `UsageRepository` to track usage keyed by `(UsageCategory, modelName)` (`STS`, `SUMMARIZATION`, `STT`, `TTS`, `CHAT_AGENT`), recording duration, token counts (text/audio input & output), character counts, and USD cost across daily, monthly, and total buckets.
- **Live Usage Display**:
  - **Live Tutor**: Update the usage chip to display live session duration, tokens, and `$` cost as turns complete (alongside Today's total).
  - **Live Summary**: Display compact token and `$` cost metadata on generated summaries and summary entries.
  - **Chat**: Display a live session/today tokens and `$` cost chip in the Chat header plus a subtle per-reply breakdown (STT, Agent, TTS) on assistant turns.
- **Redesigned Settings Stats Screen**: Replace the single flat list with three elevated cards — **Live** (`STS` + divider + `Summarization`), **Chat** (`STT`, `TTS`, `Agent`), and **Total** (`STS`, `TTS`, `STT`, and combined `LLM` = Live Summarization + Chat Agent, separated by divider lines) — where every Today / Month / Total row always shows both usage units (`min`/duration, `tokens`, `chars`) and `$` cost.

## Capabilities

### New Capabilities
- `model-catalog-and-pricing`: Unified model catalog with live OpenRouter pricing fetch/cache, bundled xAI/OpenAI rate table, provider model search, and persistent custom model definitions with optional user-entered rates.
- `openrouter-realtime-provider`: OpenRouter Realtime WebSocket speech-to-speech provider (`wss://openrouter.ai/api/alpha/realtime`) for Live Tutor supporting `openai/gpt-realtime-2.1`, `openai/gpt-realtime-2.1-mini`, and `x-ai/grok-voice` initially, plus OpenRouter chat-completions routing for Live Summarization and Chat Agent.

### Modified Capabilities
- `tutor-settings`: Support provider model search, custom model creation/selection, and pricing display across all five model pickers; enable `openrouter` for Live Tutor and Chat Agent; redesign the Stats screen into three elevated cards (**Live**, **Chat**, **Total**) showing both units and `$` cost for Today / Month / Total.
- `usage-tracking`: Track usage by `(UsageCategory, modelName)` with duration, tokens, characters, and USD cost across daily, monthly, and total buckets in `UsageRepository`.
- `speech-to-speech-provider`: Add vendor-agnostic usage reporting events on `VoiceSessionEvent` so `TutorSessionController` captures live token/duration/cost metrics per turn and session.
- `session-summarization`: Parse and return LLM token/cost usage from summarization requests and record it under `SUMMARIZATION`.
- `chat-tutor-pipeline`: Return and record usage metadata from STT, Chat Agent, and TTS steps (`STT`, `CHAT_AGENT`, `TTS`).
- `live-tutor-ui`: Display live session duration, tokens, and `$` cost in the Live Tutor chip and compact token/cost info on Live Summary results.
- `chat-tutor-ui`: Display a live session/today usage & `$` cost header chip and per-reply STT/Agent/TTS usage breakdown in Chat.

## Impact

- **Code**: `core/usage/` (domain model, snapshot serialization, DataStore persistence), `settings/` (catalog, search, custom models, pricing, `SettingsSetupScreen`, `SettingsStatsScreen`), `livetutor/` (OpenRouter realtime provider, protocol `usage` parsing, `TutorSessionController`, `OpenAiCompatibleSessionSummarizer`, `LiveTutorViewModel`/`Screen`), `chat/` (`ChatProviders`, `ChatTurnOrchestrator`, `OpenAiCompatibleChatAgentProvider`, `OpenRouterSttProvider`, `OpenRouterTtsProvider`, `ChatViewModel`/`Screen`), and `core/di/AppModule.kt`.
- **External APIs**: OpenRouter `GET /api/v1/models`, `wss://openrouter.ai/api/alpha/realtime`, `POST /api/v1/chat/completions`; optional `GET /v1/models` on OpenAI and xAI when keyed.
- **Persistence**: Backward-compatible migration/extension of `usage_stats` DataStore schema and new DataStore keys for cached OpenRouter catalog/pricing and user-defined custom models.
