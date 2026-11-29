# Design: Model Usage Time Tracking

## 1. Shared Core Placement (`core/usage/`)

Per `AGENTS.md`, code shared by two or more features (`livetutor` and `settings`) belongs in `core/`.
- `shared/src/core/usage/domain/UsageStats.kt` defines `ModelUsage` and `TimeProvider`.
- `shared/src/core/usage/domain/UsageRepository.kt` defines `observeUsage(): Flow<List<ModelUsage>>` and `addUsage(modelName: String, seconds: Long)`.
- `shared/src/core/presentation/design_system/format/DurationFormatter.kt` provides `formatUsageDuration(totalSeconds: Long): String` (`0s`, `45s`, `12m 05s`, `1h 05m 30s`).

## 2. Preferences Persistence & Rollover (`UsageSnapshot` + `AndroidUsageRepository`)

- **DataStore file**: Dedicated `preferencesDataStore(name = "usage_stats")` in `shared/src@android/core/usage/data/AndroidUsageRepository.kt`, separate from `app_settings` and `secure_credentials`.
- **Keys**:
  - `usage_daily_date` (`YYYY-MM-DD`)
  - `usage_daily_by_model` (JSON `Map<String, Long>`)
  - `usage_month` (`YYYY-MM`)
  - `usage_monthly_by_model` (JSON `Map<String, Long>`)
  - `usage_total_by_model` (JSON `Map<String, Long>`)
- **Rollover**: `UsageSnapshot.effectiveFor(now, timeZone)` clears `dailyByModel` when `dailyDate != today` and clears `monthlyByModel` when `monthKey != currentMonth`. Applied on both reads (`observeUsage()`) and writes (`addUsage()`), so stale buckets never appear even before the next session.
- **Koin**: `androidCoreModule` in `shared/src@android/core/di/AndroidCoreModule.kt` binds `AndroidUsageRepository` as `UsageRepository` and is registered in `MainActivity.kt`.

## 3. Session Timing in `TutorSessionController`

- `TutorUsagePort` in `shared/src/livetutor/domain/TutorPorts.kt` keeps `livetutor` decoupled from `core/usage` and `settings`. `AppModule.kt` bridges `TutorUsagePort` to `UsageRepository`.
- `TutorSessionController` captures `activeSessionModel = settings.modelName` at `start()` and sets `connectedAt = nowProvider()` on `VoiceSessionEvent.Connected`.
- `teardownResources(session)` atomically consumes `connectedAt` and `activeSessionModel` once, computes `(nowProvider() - startedAt).inWholeSeconds`, and records `seconds > 0` inside `withContext(NonCancellable)`. Failed connections before `Connected` or duplicate teardowns never double-log.

## 4. UI Placement

- **Live Tutor (`LiveTutorScreen.kt`)**: Wraps screen content in a `Box` and places a compact `Surface` chip at `Alignment.BottomEnd` (`Today (<modelName>): <duration>`). No `HintCard` is used.
- **Settings (`SettingsScreen.kt`)**: Adds a dedicated `Usage` `CustomElevatedCard` at the bottom of the scrollable `Column` listing each tracked model with `Today`, `This month`, and `Total` durations.
