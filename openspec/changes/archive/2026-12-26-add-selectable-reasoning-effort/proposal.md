# Proposal

## Why

All LLM calls in the app currently send no reasoning-effort parameter, so every provider/model silently uses its own (often expensive or slow) default — e.g. Grok text and Grok Voice default to `high`, OpenAI realtime to `low`, OpenRouter realtime to `medium`. Users cannot trade reasoning depth against latency and cost per role, even though every supported vendor API exposes a selectable effort level.

## What Changes

- Add a vendor-agnostic `ReasoningEffort` selection (`Auto`, `None`, `Minimal`, `Low`, `Medium`, `High`, `XHigh`) that can be configured **separately for each of the three LLM roles**: Live Tutor STS voice, Live Tutor summarization, and Chat agent.
- `Auto` is the default for all three roles and means "omit the reasoning parameter; use the provider/model default" — identical to today's behavior, no migration needed.
- Settings -> Setup gains one reasoning-effort picker row directly below each role's model picker, in the exact style of the existing Provider/Model picker rows:
  - Below the voice model picker (whose label is renamed from "Model" to "STS Model").
  - Below the "Summarization Model" picker.
  - Below the "Chat Agent Model" picker.
- Each picker dialog lists only the efforts supported by the currently selected provider + model for that role. When the selected model does not support reasoning effort at all (e.g. `grok-4.20-non-reasoning`), the field is disabled and displays "Unsupported".
- Switching a role's model (or provider) resets that role's effort to `Auto` when the selected effort is not supported by the new model.
- Reasoning support per model is resolved from a built-in capability table for bundled xAI/OpenAI models and from OpenRouter's per-model `reasoning.supported_efforts` metadata for catalog/searched models. Unknown/custom models default to unsupported.
- Wire translation happens only in the `data/` layer: OpenAI/xAI Chat Completions use `reasoning_effort`, OpenRouter Chat Completions use `reasoning: {effort}`, and realtime providers use `session.reasoning.effort` in `session.update`, clamped to each provider's supported scale (xAI Grok Voice: `high`/`none`; OpenRouter realtime: `low`/`medium`/`high`; OpenAI realtime: `minimal`…`xhigh`). Unsupported combinations are omitted client-side rather than sent, so a stale selection can never cause a provider 400.
- When an explicit effort is sent on a Chat Completions request, the hardcoded sampling `temperature` is omitted (some reasoning models reject temperature combined with reasoning effort); `Auto` keeps today's temperature behavior unchanged.

## Capabilities

### New Capabilities

_None._

### Modified Capabilities

- `tutor-settings`: `AppSettings` gains three persisted per-role reasoning-effort settings (STS voice, summarization, Chat agent) defaulting to `Auto`; Setup screen gains the three picker rows (with the voice model row renamed to "STS Model"), unsupported-state rendering, and effort reset on model/provider switch.
- `speech-to-speech-provider`: `VoiceSessionConfig` gains a vendor-agnostic reasoning-effort field carried into every realtime session.
- `grok-voice-provider`: `session.update` carries `reasoning.effort` mapped to Grok Voice's binary scale (`high` default / `none`).
- `openai-realtime-provider`: `session.update` carries `reasoning.effort` (`minimal`…`xhigh`, default `low`).
- `openrouter-realtime-provider`: `session.update` carries `reasoning.effort` on OpenRouter realtime's `low`/`medium`/`high` scale.
- `chat-tutor-pipeline`: the Chat agent turn generation accepts a reasoning effort and sends it per provider wire format; per-turn usage capture is unchanged.
- `session-summarization`: summarization accepts a reasoning effort and sends it per provider wire format.
- `model-catalog-and-pricing`: catalog entries gain optional reasoning-support metadata (built-in table + OpenRouter `supported_efforts`) used to populate the effort pickers.

## Impact

- **Settings domain/data:** new `ReasoningEffort` type in `core` (shared by livetutor + chat features), three new `AppSettings` fields, `SettingsRepository`/`SettingsLocalDataSource` updates, Android DataStore keys with `Auto` fallback for absent values, and port mappings in `core/di` (`TutorSessionSettings`, `ChatSettings`).
- **Settings UI:** three new picker rows and dialogs in `SettingsSetupScreen` (reusing `PickerSelectorRow`, extended with a disabled/unsupported state), "Model" → "STS Model" label rename, `SettingsUiState`/`SettingsAction`/`SettingsViewModel` additions including effort-reset-on-model-switch logic.
- **Livetutor:** `VoiceSessionConfig` field, `SessionSummarizer` parameter, and the three realtime protocol DTOs (`GrokRealtimeProtocol`, `OpenAiRealtimeProtocol`, `OpenRouterRealtimeProtocol`) plus `OpenAiCompatibleSessionSummarizer` request payload.
- **Chat:** `ChatAgentProvider.generateTurn` parameter, `ChatTurnOrchestrator` plumbing, `OpenAiCompatibleChatAgentProvider` request payload.
- **Catalog:** built-in reasoning-support table alongside `BuiltInModelRates`, extension of `OpenRouterModelCatalogClient`/`OpenRouterCatalogEntry` and `ProviderModelOption` to carry supported efforts, `RegistryProviderCatalog` wiring.
- **Tests:** unit tests for capability resolution/clamping, protocol payload mapping per provider, settings persistence/reset behavior, and provider payload tests for omitted temperature with explicit effort. No UI/E2E test tasks per project rules.
- **Docs/research spikes carried into design:** OpenRouter-realtime effort scale for the `x-ai/grok-voice` slug, xAI `temperature` + `reasoning_effort` compatibility, and whether xAI `completion_tokens` already includes reasoning tokens for usage accounting.
