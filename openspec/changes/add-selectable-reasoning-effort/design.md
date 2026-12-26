# Design

## Context

See `proposal.md` for motivation. Implementation-relevant current state:

- Four LLM call surfaces send no reasoning parameter today: three realtime `session.update` builders (`GrokRealtimeProtocol`, `OpenAiRealtimeProtocol`, `OpenRouterRealtimeProtocol`) fed by `VoiceSessionConfig`, plus two OpenAI-compatible Chat Completions callers (`OpenAiCompatibleChatAgentProvider` with hardcoded `temperature = 0.4`, `OpenAiCompatibleSessionSummarizer` with `temperature = 0.3`).
- Settings already follow a per-role pattern: `AppSettings` fields per role (`modelName`, `summarizationModelName`, `chatAgentModelName`), DataStore string keys in `AndroidSettingsLocalDataSource` (`cefr_level` precedent via `CefrLevel.fromCode`), `PickerSelectorRow` rows in `SettingsSetupScreen`, and model-reset-on-provider-switch logic in `SettingsViewModel`.
- Vendor facts (verified against official docs during exploration):
  - Text, OpenAI (`reasoning_effort`): `gpt-5.4`/`gpt-5.4-mini` accept `none` (default), `low`, `medium`, `high`, `xhigh` and reject `minimal`; `gpt-6.3-astra`/`gpt-6.2-sol` reject `none`; `gpt-6-luna` accepts `none`…`max` (Chat Completions rejects `max` for some models).
  - Text, xAI (`reasoning_effort`): `grok-4.7`/`4.6` accept `low`…`xhigh` (default `high`, `none` rejected); `grok-4.5` lacks real `xhigh`; `grok-4.3` accepts only `none`/`low`/`medium`; `grok-4.20-reasoning` and `grok-4.20-non-reasoning` reject the parameter entirely.
  - Text, OpenRouter: unified `reasoning: {effort}` (or `reasoning_effort` shorthand); `GET /api/v1/models` exposes per-model `reasoning.supported_efforts`, `default_effort`, and `mandatory` flags.
  - Realtime: OpenAI `session.reasoning.effort` accepts `minimal`…`xhigh` (default `low`); Grok Voice accepts only `"high"` (default) / `"none"`; OpenRouter realtime accepts `low`/`medium`/`high` and rejects `"minimal"` with `unsupported_option`.
  - OpenAI documents that combining `temperature`/`top_p` with reasoning effort on `gpt-5.4` can produce HTTP 400. Reasoning tokens are billed as output tokens.

## Goals / Non-Goals

**Goals:**

- Three independently selectable, persisted reasoning-effort settings (STS voice, summarization, Chat agent), defaulting to `Auto` (omit field) so upgrading changes no behavior, cost, or latency.
- Picker UI in the exact existing row/dialog style; options filtered to the selected model; disabled "Unsupported" state when the model has no reasoning support.
- Vendor-agnostic domain types only; all wire formats, clamping, and capability knowledge confined to `data/` and the catalog layer.
- A stale or unsupported selection can never produce a provider HTTP 400 (client-side omit/clamp).

**Non-Goals:**

- No `max_tokens` / `reasoning.max_tokens` budget setting and no `max` effort level in v1 (supported only by some models/APIs; revisit later).
- No change to usage/pricing accounting beyond continuing to record reported completion tokens (reasoning tokens are already part of reported output usage on OpenAI; see Risks for xAI).
- No mid-conversation effort changes, no prompt changes, no new providers/models.
- No custom-model reasoning metadata entry UI (custom models report unsupported, same as unpriced custom models today).

## Decisions

### 1. `ReasoningEffort` enum lives in `core`, not in a feature

`enum class ReasoningEffort { AUTO, NONE, MINIMAL, LOW, MEDIUM, HIGH, XHIGH }` with wire names (`auto` is never sent; others map to lowercase) and a `fromWireName` fallback to `AUTO`, placed under `core` (e.g. `core/domain` or alongside `core/pricing`) because livetutor and chat both consume it and features must not import each other or `settings`. `AppSettings` stores the enum; feature ports carry it (`TutorSessionSettings.reasoningEffort`, `ChatSettings.agentReasoningEffort`, `VoiceSessionConfig.reasoningEffort`, `SessionSummarizer.summarize(..., reasoningEffort)`, `ChatAgentProvider.generateTurn(..., reasoningEffort)`).

_Alternative rejected:_ enum in `settings.domain` — would force cross-feature imports; enum duplicated per feature — drift risk.

### 2. `Auto` is a first-class value meaning "omit the parameter"

`Auto` maps to no wire field on every surface, preserving each provider/model default exactly as today. Defaults for all three new settings are `Auto`; absent DataStore keys decode to `Auto`, so no migration is needed.

_Alternative rejected:_ explicit default (e.g. `LOW`) — silently changes cost/latency on upgrade and 400s on models like `grok-4.20-*`.

### 3. Capability resolution is hybrid, mirroring pricing resolution

`ProviderModelOption` gains optional reasoning-support metadata (supported efforts set; empty/absent = unsupported), resolved in this order:

1. OpenRouter catalog `reasoning.supported_efforts` (parsed in `OpenRouterModelCatalogClient`, cached with pricing in `OpenRouterModelCache`); if `mandatory` is true, `None` is excluded from offered efforts.
2. Built-in capability table (new `BuiltInReasoningSupport`-style object next to `BuiltInModelRates`) keyed by model ID covering all bundled models for voice, summarization, and Chat agent roles, seeded from the vendor matrix in Context.
3. Custom/unknown models: unsupported.

The Settings UI (which already consumes `ProviderModelOption` lists) derives each picker's options and enabled state from this metadata, so no new lookup path is needed in presentation. The `data/` layer independently re-checks support before sending (defense against provider/model switch races) and omits unsupported combinations.

_Alternative rejected:_ deriving support from model-ID string heuristics in the UI — fragile and duplicated across layers.

### 4. Wire translation and clamping happen only in `data/`

| Surface | Wire format | Mapping |
|---|---|---|
| OpenAI/xAI Chat Completions | `reasoning_effort: "<wire>"` | explicit + supported only; else omitted |
| OpenRouter Chat Completions | `reasoning: {effort: "<wire>", exclude: true}` | explicit + supported only (`exclude` keeps reasoning text out of the payload; tokens still billed) |
| OpenAI Realtime | `session.reasoning.effort` | `minimal`…`xhigh` passthrough; `None`/`Auto` omitted |
| Grok Voice Realtime | `session.reasoning.effort` | `None` → `"none"`; any other explicit → `"high"`; `Auto` omitted |
| OpenRouter Realtime | `session.reasoning.effort` | `Low`→`low`, `Medium`→`medium`, `High`/`XHigh`→`high`, `Minimal`/`None` clamped to `low`-scale or omitted; never `minimal`/`none` verbatim |

DTOs add nullable fields serialized with the existing `explicitNulls = false` JSON configs, so `Auto` naturally omits them.

### 5. Temperature is omitted only when an explicit effort is sent

Both text providers currently hardcode temperature (0.4 Chat, 0.3 summarizer). When the resolved request includes a reasoning effort, temperature is dropped from that request (OpenAI 400 risk; harmless elsewhere); when `Auto` or omitted-after-clamp, today's temperature is sent unchanged. This keeps `Auto` byte-identical to current behavior.

### 6. UI reuses `PickerSelectorRow` with a new disabled state

`PickerSelectorRow` gains an `enabled: Boolean = true` parameter. Effort rows are added directly below the STS Model (renamed from "Model"), Summarization Model, and Chat Agent Model rows in `SettingsSetupScreen`, each opening a picker dialog in the existing model-picker style listing `Auto` plus the model's supported efforts. Disabled rows show "Unsupported" as the value and ignore taps (greyed card, no "Change" affordance). `SettingsViewModel` resets a role's effort to `Auto` when its model/provider switch makes the selected effort unsupported (mirroring existing model-reset logic), and forces `Auto` when the model supports no reasoning at all.

### 7. Persistence follows the CEFR precedent

Three new DataStore string keys (`sts_reasoning_effort`, `summarization_reasoning_effort`, `chat_agent_reasoning_effort`) storing the enum name/wire value; decode falls back to `Auto` for absent/unknown values. `SettingsRepository`/`SettingsLocalDataSource` gain three update functions following the existing trim-and-delegate pattern (enum values need no validation beyond decode fallback).

## Risks / Trade-offs

- **OpenRouter realtime + `x-ai/grok-voice` scale unverified** → Docs describe `low`/`medium`/`high` generically; if the Grok slug only accepts `high`/`none`, sending `low` could error. Mitigation: verification spike task before implementing the OpenRouter realtime mapping; worst case the slug maps like direct Grok Voice (spec already forbids off-scale verbatim values, so only the mapping table changes).
- **xAI `temperature` + `reasoning_effort` compatibility undocumented** → Mitigated by Decision 5 (temperature dropped whenever an effort is sent, for all providers).
- **Usage accounting for reasoning tokens** → OpenAI `completion_tokens` includes reasoning tokens; whether xAI `completion_tokens` likewise includes its separately reported `reasoning_tokens` must be verified in a spike. If not, `HIGH`/`XHIGH` text usage would be under-billed in Stats until the usage DTOs are extended (separate follow-up; specs here only require recording reported tokens as today).
- **Cost surprise at high efforts** → Reasoning tokens bill as output tokens and no max-token cap is set today. Mitigation: `Auto` default, `HIGH`/`XHIGH` are opt-in per role, and existing Stats visibility shows the cost.
- **Catalog metadata gaps for searched direct-provider models** → OpenAI/xAI `/v1/models` search results have no reasoning metadata; mitigation: built-in table covers bundled models, searched unknown models fall back to unsupported (field disabled) rather than guessing.

## Migration Plan

Additive only: new settings default to `Auto`, new DataStore keys are absent-tolerant, no schema or stored-data migration. Rollback is removing the fields/UI; persisted effort keys become inert and are ignored by older builds. Ship order: core enum + capability table + catalog metadata → settings persistence/ports → data-layer wire translation → UI rows/dialogs → tests.

## Open Questions

- OpenRouter realtime effort scale for the `x-ai/grok-voice` slug — **spike result (2026-12-26)**: OpenRouter's realtime documentation (https://openrouter.ai/docs/guides/overview/multimodal/realtime) does not document a `reasoning.effort` scale for `x-ai/grok-voice`; its model section covers protocol/caller transcripts/function calling/billing only, and states tool definitions are relayed to xAI unchanged. The documented OpenRouter realtime scales are per-model (e.g. Gemini Live Duplex: `low`/`medium`/`high`, with `minimal` refused as a non-fatal `unsupported_option` that leaves the session open). The slug is also absent from `GET /api/v1/models` (realtime alpha uses a separate catalog). Decision 4's mapping therefore stands unchanged: clamp onto the `low`/`medium`/`high` scale and never send `minimal`/`none`/`xhigh` verbatim — worst case an off-scale value for the underlying model is refused non-fatally by OpenRouter/xAI rather than failing the session setup client-side.
- Does xAI Chat Completions `usage.completion_tokens` already include `reasoning_tokens`? — **spike result (2026-12-26)**: No. xAI's Chat Completions docs example reports `prompt_tokens=32`, `completion_tokens=9`, `completion_tokens_details.reasoning_tokens=94`, `total_tokens=135` (32 + 9 + 94), i.e. `completion_tokens` excludes reasoning tokens on xAI (unlike OpenAI, where it includes them), while `total_tokens` includes both. Per the specs, this change continues recording reported tokens as today with no code change; the resulting under-counting of xAI reasoning-token cost in Stats at explicit `HIGH`/`XHIGH` efforts is a follow-up usage-accounting issue (extend usage DTOs to add `reasoning_tokens`), out of scope here.
