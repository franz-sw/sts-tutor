# Tasks

## 1. Category-Scoped Usage Tracking & Migration (`core/usage/`)

- [ ] 1.1 Add `UsageCategory` (`STS`, `SUMMARIZATION`, `STT`, `TTS`, `CHAT_AGENT`), `UsageMetrics` (`seconds`, `inputTokens`, `outputTokens`, `audioInputTokens`, `audioOutputTokens`, `characters`, `costUsd`), and `CategoryModelUsage` in `shared/src/core/usage/domain/`, updating `UsageRepository` to record and observe `(UsageCategory, modelName)` usage, and verify with `.\kotlin.bat check`.
- [ ] 1.2 Update `UsageSnapshot` and `AndroidUsageRepository` (`shared/src@android/core/usage/data/`) to persist category-scoped metrics in `usage_stats` DataStore with daily/monthly rollovers and migrate legacy `Map<String, Long>` seconds-only entries into `STS:<modelName>`, and verify with unit tests in `UsageSnapshotTest` via `.\kotlin.bat test`.

## 2. Hybrid Pricing & Cost Calculation (`core/pricing/`)

- [ ] 2.1 Create `ModelPricing`, `BuiltInModelRates` (xAI/OpenAI voice, text, and OpenRouter STT/TTS defaults), and `CostCalculator` (precedence: provider-reported cost -> custom model rates -> cached OpenRouter pricing -> bundled rates -> null) in `shared/src/core/pricing/`, and verify all pricing precedence and edge cases with `CostCalculatorTest` via `.\kotlin.bat test`.
- [ ] 2.2 Implement `OpenRouterModelCatalogClient` (`GET https://openrouter.ai/api/v1/models` with `q` / `output_modalities` / `endpoints` filtering) and Android DataStore cache (`openrouter_models_cache`) with offline fallback, and verify JSON parsing and caching with unit tests via `.\kotlin.bat test`.

## 3. Searchable Model Catalog, Custom Models & Settings Setup (`settings/` & `core/di/`)

- [ ] 3.1 Extend `SettingsLocalDataSource`, `AndroidSettingsLocalDataSource`, and `SettingsRepository` to persist `CustomModel` entries (scoped by `providerId`, `ModelRole`, and optional `ModelPricing`), and verify persistence and deletion with unit tests in `SettingsRepositoryImplTest` via `.\kotlin.bat test`.
- [ ] 3.2 Upgrade `ProviderCatalog` and `RegistryProviderCatalog` to expose pricing metadata on model options, support `searchModels(providerId, role, query)` (OpenRouter `/api/v1/models`, OpenAI/xAI `/v1/models` when keyed, local fallback), include `openrouter` in Chat Agent providers, and verify catalog resolution and search filtering with unit tests via `.\kotlin.bat test`.
- [ ] 3.3 Update `SettingsViewModel`, `SettingsUiState`, and `SettingsAction` to remove strict allowlist rejection for searched/custom models, drive live search & custom model creation/deletion, and validate with `SettingsViewModelTest` via `.\kotlin.bat test`.
- [ ] 3.4 Update `SettingsSetupScreen` model picker dialogs (Voice, Summarization, Chat STT, Chat TTS, Chat Agent) to display per-model USD pricing, a search bar, and an "Add custom model" dialog with optional rate inputs, and verify compilation via `.\kotlin.bat check`.

## 4. OpenRouter Live Tutor Provider & Realtime Usage Parsing (`livetutor/`)

- [ ] 4.1 Add `VoiceSessionEvent.UsageReported` to `shared/src/livetutor/domain/VoiceSessionEvent.kt` and update `OpenAiRealtimeProtocol` and `GrokRealtimeProtocol` to parse `response.done.response.usage` instead of discarding it, and verify protocol parsing with unit tests via `.\kotlin.bat test`.
- [ ] 4.2 Implement `OpenRouterVoiceProvider`, `OpenRouterRealtimeProtocol`, and `OpenRouterRealtimeSession` in `shared/src/livetutor/data/` connecting to `wss://openrouter.ai/api/alpha/realtime` with initial models `openai/gpt-realtime-2.1`, `openai/gpt-realtime-2.1-mini`, and `x-ai/grok-voice`, handling model-specific transcription config and `UsageReported` events, and register it in `LiveTutorModule`; verify with unit tests for session setup and protocol events via `.\kotlin.bat test`.
- [ ] 4.3 Update `TutorSessionController` and `TutorUsagePort` (`core/di/AppModule.kt`) to accumulate live session tokens, duration, and `CostCalculator`-computed USD cost, expose reactive session usage state, and record `STS` metrics to `UsageRepository`; verify with `TutorSessionController` unit tests via `.\kotlin.bat test`.

## 5. OpenRouter LLM Routing & Live Usage in Summarization & Chat (`livetutor/` & `chat/`)

- [ ] 5.1 Update `OpenAiCompatibleSessionSummarizer` to support `providerId = "openrouter"` (`https://openrouter.ai/api/v1/chat/completions`), parse `usage` (`prompt_tokens`, `completion_tokens`, `cost`), compute cost, record `SUMMARIZATION` usage via `UsageRepository`, and return usage metrics in the summary result; verify with unit tests via `.\kotlin.bat test`.
- [ ] 5.2 Update `OpenAiCompatibleChatAgentProvider` (adding `"openrouter"` endpoint + `usage` parsing), `OpenRouterSttProvider`, `OpenRouterTtsProvider`, and `ChatTurnOrchestrator` to compute and record `STT`, `CHAT_AGENT`, and `TTS` usage via `ChatUsagePort` and attach `ChatTurnUsage` to turn results/messages; verify with unit tests in `ChatTurnOrchestrator` tests via `.\kotlin.bat test`.

## 6. Live Usage UI & Three-Card Stats Screen (`livetutor/`, `chat/`, `settings/`)

- [ ] 6.1 Update `LiveTutorViewModel` and `LiveTutorScreen` to display live session duration, tokens, and `$` cost (alongside Today's total) in the usage chip and show tokens + `$` cost on completed Live Summary results; verify ViewModel state updates with `LiveTutorViewModelTest` via `.\kotlin.bat test`.
- [ ] 6.2 Update `ChatViewModel`, `ChatUiState`, and `ChatScreen` to show a live session/today tokens & `$` cost header chip and a subtle per-reply STT/Agent/TTS usage & `$` cost caption on assistant bubbles; verify ViewModel state updates with `ChatViewModelTest` via `.\kotlin.bat test`.
- [ ] 6.3 Redesign `SettingsStatsScreen` and `SettingsViewModel` stats projection into three `ElevatedCard`s — **Live** (`STS` + divider + `SUMMARIZATION`), **Chat** (`STT`, `TTS`, `CHAT_AGENT`), and **Total** (`STS`, `TTS`, `STT`, combined `LLM = SUMMARIZATION + CHAT_AGENT` separated by dividers) — showing both units (`min`/duration, `tokens`, `chars`) and `$` cost for every Today, This month, and Total row; verify projection logic with `SettingsViewModelTest` via `.\kotlin.bat test` and full build with `.\kotlin.bat check`.
