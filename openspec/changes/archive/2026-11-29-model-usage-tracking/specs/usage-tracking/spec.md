# usage-tracking Specification

## Purpose

Tracks and persists voice tutoring session duration in seconds per model across daily, monthly, and total buckets.

## ADDED Requirements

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
The system SHALL persist usage buckets on Android in a dedicated DataStore Preferences store (`usage_stats`) so recorded usage survives process restarts.

#### Scenario: Usage survives restart
- **WHEN** usage is recorded for a model and the app is restarted on the same day
- **THEN** `observeUsage()` emits the previously persisted `dailySeconds`, `monthlySeconds`, and `totalSeconds`
