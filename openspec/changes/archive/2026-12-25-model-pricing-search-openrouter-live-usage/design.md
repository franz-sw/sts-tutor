# Design

## Context

Currently, `RegistryProviderCatalog` (`shared/src/core/di/RegistryProviderCatalog.kt`) exposes static, hardcoded model lists with no pricing, search, or custom model persistence, and `SettingsViewModel` rejects any `modelName` not in those lists. `UsageRepository` (`shared/src/core/usage/`) tracks only wall-clock seconds per `modelName` in Android DataStore (`usage_stats`), while realtime WebSocket protocols (`OpenAiRealtimeProtocol`, `GrokRealtimeProtocol`), `OpenAiCompatibleSessionSummarizer`, and Chat providers (`OpenRouterSttProvider`, `OpenAiCompatibleChatAgentProvider`, `OpenRouterTtsProvider`) discard `usage` metadata. OpenRouter is already a registered credential in `SecureCredentialStore` (`providerId = "openrouter"`) for Chat STT/TTS, but is not yet wired for Live Tutor, Live Summarization, or Chat Agent.

All changes must preserve KMP feature boundaries (`presentation` -> `domain` <- `data`, shared cross-feature contracts in `core/`), use Koin DSL modules without annotations, and keep `shared/src@android/` isolated for DataStore persistence.

## Goals / Non-Goals

**Goals:**
- Track usage across all five AI interaction categories (`STS`, `SUMMARIZATION`, `STT`, `TTS`, `CHAT_AGENT`) with duration, tokens, characters, and USD cost across daily, monthly, and total buckets.
- Provide hybrid pricing resolution (provider-reported cost -> custom rates -> cached OpenRouter `/api/v1/models` -> bundled xAI/OpenAI rate table).
- Support provider-aware model search and persistent custom models with optional pricing across all five model pickers in `Settings -> Setup`.
- Add `openrouter` as a Live Tutor `SpeechToSpeechProvider` (`wss://openrouter.ai/api/alpha/realtime`) and route Live Summarization and Chat Agent completions through OpenRouter when selected.
- Surface live usage & cost in Live Tutor, Live Summary, and Chat, and redesign `SettingsStatsScreen` into **Live**, **Chat**, and **Total** elevated cards.

**Non-Goals:**
- Server-side account billing sync or OpenRouter credit-balance management.
- iOS DataStore or Keystore implementations (`src@ios/` remains stubbed).
- Persisting per-turn usage breakdown in Room for historical Chat sessions loaded from disk (live/in-session turns display per-reply breakdown; `UsageRepository` persists all aggregates).

## Decisions

### 1. Category-Scoped Usage Model & Backward-Compatible Migration (`core/usage/`)
- **Decision**: Replace `ModelUsage(modelName, dailySeconds, monthlySeconds, totalSeconds)` with category-scoped `CategoryModelUsage(category: UsageCategory, modelName: String, daily: UsageMetrics, monthly: UsageMetrics, total: UsageMetrics)` where `UsageCategory` is `STS`, `SUMMARIZATION`, `STT`, `TTS`, `CHAT_AGENT`, and `UsageMetrics` holds `seconds`, `inputTokens`, `outputTokens`, `audioInputTokens`, `audioOutputTokens`, `characters`, and `costUsd`.
- **Storage key**: `UsageSnapshot` keys maps by `"${category.name}:$modelName"` in DataStore `usage_stats`. On read, legacy `usage_daily_by_model` / `usage_monthly_by_model` / `usage_total_by_model` (`Map<String, Long>`) entries are migrated into `STS:<modelName>` with `seconds` preserved and zero tokens/cost.
- **Alternative considered**: Keeping `modelName` as the sole key. Rejected because the same LLM (e.g. `grok-4.7`) can be used for both Live Summarization and Chat Agent, which must appear separately in the **Live** and **Chat** cards and be combined into the **LLM** row of the **Total** card.

### 2. Hybrid Pricing & Cost Calculation (`core/pricing/`)
- **Decision**: Introduce `ModelPricing` (per-token text/audio input & output, per-minute, per-character, per-request USD rates) and `CostCalculator` in `core/pricing/` (shared by `settings`, `livetutor`, and `chat`).
- **Resolution precedence**:
  1. Explicit `costUsd` reported in provider response `usage` (e.g., OpenRouter completions).
  2. User-configured `ModelPricing` on a matching `CustomModel`.
  3. Cached OpenRouter catalog pricing from `GET https://openrouter.ai/api/v1/models`.
  4. Bundled `BuiltInModelRates` for xAI and OpenAI built-in voice/text models.
  5. `null` (unpriced; UI displays tokens/units with `—` for cost).
- **OpenRouter cache**: `OpenRouterModelCatalogClient` fetches `GET /api/v1/models` with `q` / `output_modalities` / `endpoints` filters during search, and caches fetched model metadata + pricing in Android DataStore (`openrouter_models_cache`) so pricing survives offline restarts.

### 3. Unified Searchable Model Picker & Custom Models (`settings/`)
- **Decision**: Store `CustomModel(id, displayName, providerId, role: ModelRole, pricing: ModelPricing?)` in DataStore (`custom_models`) via `SettingsLocalDataSource`.
- **Search**: `ProviderCatalog` gains `suspend fun searchModels(providerId: String, role: ModelRole, query: String): Result<List<CatalogModelOption>>`:
  - `openrouter`: queries `GET https://openrouter.ai/api/v1/models` (filtered by modality/endpoint for `ModelRole` and `q`), merging pricing.
  - `openai_realtime` / `grok_voice`: queries `GET https://api.openai.com/v1/models` or `GET https://api.x.ai/v1/models` using the stored API key (if present) and filters by `query` locally.
  - Offline/unkeyed fallback filters built-in + custom + cached models locally.
- **Validation**: `SettingsViewModel` removes the strict allowlist rejection so searched and custom models can be saved in `AppSettings`.

### 4. OpenRouter Live Tutor Provider & Protocol Usage Parsing (`livetutor/`)
- **Decision**: Add `OpenRouterVoiceProvider` (`id = "openrouter"`, `displayName = "OpenRouter"`) in `livetutor/data/` with initial `supportedModels`: `openai/gpt-realtime-2.1` (default), `openai/gpt-realtime-2.1-mini`, and `x-ai/grok-voice`.
- **WebSocket protocol**: Connect to `wss://openrouter.ai/api/alpha/realtime?model=$modelName` with `Authorization: Bearer $apiKey`. Send OpenAI Realtime GA `session.update` (`session.type = "realtime"`). Adapt `audio.input.transcription`: use `{}` for `x-ai/grok-voice` and `{"model": "gpt-transcribe"}` for `openai/gpt-realtime-*`.
- **Usage events**: Add `VoiceSessionEvent.UsageReported(inputTokens, outputTokens, audioInputTokens, audioOutputTokens, costUsd)` to `livetutor/domain/VoiceSessionEvent.kt`. Update `OpenAiRealtimeProtocol`, `GrokRealtimeProtocol`, and `OpenRouterRealtimeProtocol` to parse `response.done.response.usage` instead of discarding it.
- **Live accumulation**: `TutorSessionController` tracks live session `UsageMetrics` + elapsed seconds, exposes them reactively to `LiveTutorViewModel` for the bottom-right chip, and records incremental/session `STS` usage to `TutorUsagePort`.

### 5. Live Summarization & Chat Pipeline Usage Capture
- **Decision**:
  - Add `"openrouter" -> "https://openrouter.ai/api/v1/chat/completions"` in `OpenAiCompatibleSessionSummarizer` and `OpenAiCompatibleChatAgentProvider`.
  - Parse `usage` (`prompt_tokens`, `completion_tokens`, `cost`) on `ChatCompletionResponse`.
  - `OpenAiCompatibleSessionSummarizer` records `SUMMARIZATION` usage via `UsageRepository` (or port) and returns `SessionSummaryResult(summary, usageMetrics)` so `LiveTutorScreen` displays tokens and `$` cost on completion.
  - `ChatTurnOrchestrator` records `STT` (using `audioDurationMs` for per-minute/second STT pricing), `CHAT_AGENT` (tokens + cost), and `TTS` (using `reply.length` characters for per-character TTS pricing), attaching `ChatTurnUsage` to `ChatMessage` / `ChatUiState` so the Chat header chip and per-reply caption update live.

### 6. Three-Card Stats Screen (`SettingsStatsScreen`)
- **Decision**: Replace the single `UsageSummaryCard` with three `ElevatedCard`s:
  1. **Live**: `STS` model rows, `HorizontalDivider`, `SUMMARIZATION` model rows.
  2. **Chat**: `STT`, `TTS`, and `CHAT_AGENT` model rows.
  3. **Total**: `STS`, `TTS`, `STT`, and `LLM` (`SUMMARIZATION + CHAT_AGENT` aggregated) rows separated by `HorizontalDivider`s.
  - Every Today, This month, and Total cell renders both formatted units (`min`/duration, `tokens`, `chars`) and formatted USD cost (`$0.0000` / `$0.00`).

## Risks / Trade-offs

- **OpenRouter Realtime Alpha stability** -> Isolate OpenRouter WebSocket framing in `OpenRouterRealtimeProtocol`/`OpenRouterRealtimeSession` behind `SpeechToSpeechProvider` so upstream protocol changes require changes in only one data-layer file pair.
- **OpenRouter `/api/v1/models` response size** -> Pass `output_modalities`, `endpoints`, `limit`, and `q` query parameters and cache only slimmed `ModelCatalogEntry` records in DataStore.
- **Bundled xAI/OpenAI rate drift** -> Centralize built-in rates in `BuiltInModelRates` and allow users to override or add custom models with explicit rates at any time.
- **TTS & STT exact billing vs. estimation** -> OpenRouter `/api/v1/audio/speech` returns raw MP3 bytes without a JSON `usage` body; computing TTS cost from `reply.length` characters and STT cost from recorded `audioDurationMs` using the model's catalog rate provides accurate client-side estimates without extra network round-trips.
