# usage-tracking Specification

## Purpose

Tracks and persists voice tutoring session duration in seconds per model across daily, monthly, and total buckets.

## Requirements

### Requirement: Per-model usage aggregation in seconds
The system SHALL track voice tutoring usage in whole seconds per `modelName`, maintaining daily (`dailySeconds`), monthly (`monthlySeconds`), and cumulative (`totalSeconds`) totals in `UsageRepository`.

#### Scenario: Adding usage increments all three buckets for the model
- **WHEN** `addUsage(modelName = "grok-voice-3.0", seconds = 90)` is called on a date within the current day and month
- **THEN** `dailySeconds`, `monthlySeconds`, and `totalSeconds` for `"grok-voice-3.0"` each increase by `90`

#### Scenario: Non-positive durations are ignored
- **WHEN** `addUsage` is called with `seconds <= 0` or a blank `modelName`
- **THEN** stored usage totals remain unchanged

### Requirement: Automatic daily and monthly rollover
The system SHALL reset a bucket when the local calendar date or month changes, while preserving `totalSeconds` across rollovers.

#### Scenario: Day changes within the same month
- **WHEN** the local calendar date advances to a new day within the same month
- **THEN** `dailySeconds` resets to `0` for all models while `monthlySeconds` and `totalSeconds` retain their accumulated values

#### Scenario: Month changes
- **WHEN** the local calendar month advances to a new month
- **THEN** both `dailySeconds` and `monthlySeconds` reset to `0` for all models while `totalSeconds` retains its accumulated value

### Requirement: Persistence in Android DataStore Preferences
The system SHALL persist category-scoped usage buckets (duration, tokens, characters, and USD cost) on Android in the dedicated DataStore Preferences store (`usage_stats`) so recorded usage survives process restarts and remains backward-compatible with legacy duration-only records.

#### Scenario: Usage survives restart
- **WHEN** usage (seconds, tokens, characters, and USD cost) is recorded for a `(category, modelName)` and the app is restarted on the same day
- **THEN** `observeUsage()` emits the previously persisted daily, monthly, and total metrics

#### Scenario: Legacy seconds-only records migrate cleanly
- **WHEN** an existing `usage_stats` store contains legacy `modelName -> seconds` entries without category or cost fields
- **THEN** the repository migrates those entries into the `STS` category with their recorded seconds and zero tokens/cost without data loss

### Requirement: Category-scoped token, character, and USD cost tracking
The system SHALL record and aggregate usage in `UsageRepository` keyed by `(UsageCategory, modelName)` where `UsageCategory` is `STS`, `SUMMARIZATION`, `STT`, `TTS`, or `CHAT_AGENT`, maintaining daily, monthly, and total duration seconds, input/output/audio tokens, character counts, and USD cost.

#### Scenario: Recording LLM usage updates daily, monthly, and total tokens and cost
- **WHEN** `recordUsage` is called for `(SUMMARIZATION, "grok-4.7")` with `inputTokens = 500`, `outputTokens = 120`, and `costUsd = 0.002`
- **THEN** daily, monthly, and total buckets for `(SUMMARIZATION, "grok-4.7")` each increment by those token and cost amounts

#### Scenario: Daily and monthly rollovers reset current buckets while preserving totals
- **WHEN** the local calendar date or month changes
- **THEN** daily (and on month change, monthly) duration, token, character, and USD cost buckets reset to zero while total buckets retain their accumulated values

#### Scenario: Same model used in Live Summarization and Chat Agent stays separated
- **WHEN** `"grok-4.7"` is recorded under both `SUMMARIZATION` and `CHAT_AGENT`
- **THEN** `UsageRepository` exposes distinct entries for `(SUMMARIZATION, "grok-4.7")` and `(CHAT_AGENT, "grok-4.7")`
