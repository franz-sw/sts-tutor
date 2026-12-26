# Tasks

## 1. Core enum and reasoning-support catalog metadata

- [ ] 1.1 Add vendor-agnostic `ReasoningEffort` enum (`AUTO`, `NONE`, `MINIMAL`, `LOW`, `MEDIUM`, `HIGH`, `XHIGH`) in `core` with lowercase wire names and unknown-value fallback to `AUTO`; verify with unit tests covering wire mapping and fallback decoding.
- [ ] 1.2 Add built-in reasoning-support table (next to `BuiltInModelRates`) covering all bundled voice/summarization/Chat agent models per the vendor matrix in `design.md` (including empty support for `grok-4.20-non-reasoning`/`grok-4.20-reasoning`); verify with unit tests asserting each bundled model's supported set (e.g. `gpt-5.4` excludes `minimal`, `grok-4.3` is `none`/`low`/`medium` only).
- [ ] 1.3 Extend `ProviderModelOption` with optional reasoning-support metadata and resolve it in `RegistryProviderCatalog` (built-in table for bundled models, empty for custom/unknown); verify with unit tests including the unsupported and custom-model cases.
- [ ] 1.4 Extend `OpenRouterModelCatalogClient`/`OpenRouterCatalogEntry` to parse per-model `reasoning.supported_efforts`, `default_effort`, and `mandatory` from `/api/v1/models` and cache them with pricing; verify with unit tests for parsing (including `mandatory` excluding `none`) and cached round-trip.

## 2. Settings persistence and feature ports

- [ ] 2.1 Add the three per-role reasoning-effort fields to `AppSettings` with `AUTO` defaults and extend `SettingsRepository`/`SettingsLocalDataSource` with update functions; verify with unit tests that defaults are `Auto` and updates round-trip.
- [ ] 2.2 Persist the three settings in `AndroidSettingsLocalDataSource` under new DataStore string keys with absent/unknown values decoding to `Auto`; verify with the existing Android datasource unit tests extended for the new keys (no migration needed).
- [ ] 2.3 Plumb efforts through `core/di` port mappings (`TutorSessionSettings`, `ChatSettings`) and add `reasoningEffort` to `VoiceSessionConfig`; verify with unit tests on the port mappings and the `VoiceSessionConfig` default.

## 3. Text providers (Chat agent and summarization)

- [ ] 3.1 Add `reasoningEffort` parameters to `ChatAgentProvider.generateTurn` and `SessionSummarizer.summarize`, wire them from `ChatTurnOrchestrator` and `LiveTutorViewModel` respectively; verify by existing orchestrator/ViewModel unit tests updated for the new parameter.
- [ ] 3.2 Implement wire translation in `OpenAiCompatibleChatAgentProvider` and `OpenAiCompatibleSessionSummarizer`: `reasoning_effort` for OpenAI/xAI, `reasoning: {effort, exclude: true}` for OpenRouter, omit when `Auto` or unsupported for the selected model, and omit `temperature` whenever an explicit effort is sent; verify with provider unit tests asserting request payloads for explicit, `Auto`, and unsupported (e.g. `grok-4.20-non-reasoning`) cases on each provider.
- [ ] 3.3 Verify whether xAI Chat Completions `usage.completion_tokens` already includes `reasoning_tokens` (docs/API check) and record the finding in `design.md` Open Questions; no code change expected in this change.

## 4. Realtime voice providers

- [ ] 4.1 Verify the OpenRouter realtime effort scale for the `x-ai/grok-voice` slug (docs/API spike) and finalize the mapping row in `design.md` Decision 4 accordingly; outcome recorded in `design.md` Open Questions.
- [ ] 4.2 Map reasoning effort in `GrokRealtimeProtocol` (`None` → `"none"`, any other explicit → `"high"`, `Auto` omitted) and `OpenAiRealtimeProtocol` (`minimal`…`xhigh` passthrough, `None`/`Auto` omitted) `session.update` builders, and plumb `TutorSessionController` to pass the configured effort; verify with protocol unit tests asserting payloads for `Auto`, explicit, and `None` cases.
- [ ] 4.3 Map reasoning effort in `OpenRouterRealtimeProtocol` per Decision 4 (OpenRouter `low`/`medium`/`high` scale, off-scale values clamped, never `minimal`/`none` verbatim); verify with protocol unit tests for each mapping row including `XHigh` → `"high"` and `Minimal`/`None` handling.

## 5. Settings UI

- [ ] 5.1 Extend `SettingsUiState`/`SettingsAction`/`SettingsViewModel` with the three effort values, picker open/select actions, per-role supported-effort derivation from catalog metadata, and reset-to-`Auto` on model/provider switch when the selected effort becomes unsupported; verify with ViewModel unit tests covering selection persistence, reset-on-unsupported-switch, and keep-on-supported-switch.
- [ ] 5.2 Add an `enabled` disabled state to `PickerSelectorRow` and render the three reasoning-effort rows directly below the STS Model (renamed from "Model"), Summarization Model, and Chat Agent Model rows in `SettingsSetupScreen`, with picker dialogs listing `Auto` plus supported efforts and disabled rows showing "Unsupported"; verify by `.\kotlin.bat check` compiling and by manual inspection of the Setup screen layout against the spec scenarios.

## 6. Verification

- [ ] 6.1 Run `.\kotlin.bat check` and `.\kotlin.bat test` and confirm all unit tests pass (including updated fakes for `ChatAgentProvider`, `SessionSummarizer`, and `SettingsLocalDataSource` signatures).
- [ ] 6.2 Run `openspec validate add-selectable-reasoning-effort` and confirm the change validates with no errors.

## Workflow follow-up

- Archive the change after the project's review requirements are satisfied.
- Verify the archived result.
