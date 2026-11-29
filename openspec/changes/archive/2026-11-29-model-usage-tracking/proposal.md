# Change: Model Usage Time Tracking

## Why

Users practicing with BYOK speech-to-speech models need visibility into how much voice session time they consume per model—both to pace daily practice and to monitor monthly/cumulative API usage.

## What Changes

- **Usage tracking domain & persistence (`core/usage`)**: Introduce `ModelUsage` (`modelName`, `dailySeconds`, `monthlySeconds`, `totalSeconds`), `UsageRepository`, and a pure rollover/serialization codec (`UsageSnapshot`) backed by AndroidX DataStore Preferences (`usage_stats`). Daily counters reset when the local calendar date changes; monthly counters reset when the local calendar month changes.
- **Session duration logging (`livetutor/domain`)**: Add `TutorUsagePort` and update `TutorSessionController` to measure connected voice session duration (`VoiceSessionEvent.Connected` until teardown) and record whole seconds for the model active at session start.
- **Live Tutor UI (`livetutor/presentation`)**: Expose `modelName` and `dailyUsageSeconds` in `LiveTutorUiState` and render a compact chip in the bottom-right corner of `LiveTutorScreen` showing today's usage for the active model.
- **Settings UI (`settings/presentation`)**: Expose `usageByModel` in `SettingsUiState` and render a dedicated `Usage` card at the bottom of `SettingsScreen` showing daily, monthly, and total usage in seconds/formatted duration per model.

## Out of Scope

- Per-session history tables, charts, or CSV export (DataStore aggregates per model are sufficient for v1).
- Cost/token estimation or billing limits.
- iOS `UsageRepository` persistence implementation (`src@ios/` remains stubbed).
