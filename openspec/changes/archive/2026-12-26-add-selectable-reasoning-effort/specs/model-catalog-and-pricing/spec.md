# Spec Delta

## ADDED Requirements

### Requirement: Reasoning support metadata in catalog entries
Every model entry exposed by the catalog SHALL carry optional reasoning-support metadata describing the reasoning efforts the model accepts for its role (an empty/absent set means reasoning effort is unsupported), following the same hybrid resolution as pricing: a bundled capability table for built-in xAI and OpenAI models, OpenRouter's per-model `reasoning.supported_efforts` metadata for catalog models, and unsupported for custom models without known support.

#### Scenario: Built-in non-reasoning model reports unsupported
- **WHEN** the catalog lists `grok-4.20-non-reasoning` as a summarization or Chat agent model for `grok_voice`
- **THEN** its reasoning-support metadata is empty/absent, so the corresponding reasoning-effort picker row is disabled and displays "Unsupported"

#### Scenario: Built-in reasoning model reports its supported efforts
- **WHEN** the catalog lists `grok-4.7` or an OpenAI text model such as `gpt-5.4` for a text role
- **THEN** its reasoning-support metadata lists exactly the efforts that model accepts (for example `low`, `medium`, `high`, `xhigh` for `gpt-5.4`, excluding `minimal` and including `none` only where the model accepts it)

#### Scenario: OpenRouter searched model exposes gateway effort metadata
- **WHEN** the user searches OpenRouter models in a picker and a returned model includes `reasoning.supported_efforts`
- **THEN** the catalog entry carries those supported efforts (and the model's mandatory-reasoning flag when present), and `none` is not offered when reasoning is mandatory

#### Scenario: Cached reasoning metadata survives offline restart
- **WHEN** OpenRouter catalog metadata including reasoning support was previously fetched and the app restarts without network connectivity
- **THEN** the catalog serves the locally cached reasoning-support metadata together with the cached pricing until refreshed
