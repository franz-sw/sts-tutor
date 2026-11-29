# Tasks: Model Usage Time Tracking

## 1. Core Usage Domain, Codec & Formatting
- [x] 1.1 Create `ModelUsage` and `TimeProvider` in `shared/src/core/usage/domain/UsageStats.kt` and `UsageRepository` in `shared/src/core/usage/domain/UsageRepository.kt`.
- [x] 1.2 Create `UsageSnapshot` rollover/serialization codec in `shared/src/core/usage/data/UsageSnapshot.kt` and `formatUsageDuration` in `shared/src/core/presentation/design_system/format/DurationFormatter.kt`.
- [x] 1.3 Implement `AndroidUsageRepository` in `shared/src@android/core/usage/data/AndroidUsageRepository.kt` and `androidCoreModule` in `shared/src@android/core/di/AndroidCoreModule.kt`, and register it in `androidApp/src/MainActivity.kt`.

## 2. Live Tutor Session Timing & UI
- [x] 2.1 Add `TutorUsagePort` to `shared/src/livetutor/domain/TutorPorts.kt` and wire it in `shared/src/core/di/AppModule.kt` and `shared/src/livetutor/di/LiveTutorModule.kt`.
- [x] 2.2 Update `TutorSessionController` to track `connectedAt` and active `modelName`, and flush elapsed seconds once per connected session on teardown.
- [x] 2.3 Update `LiveTutorUiState`, `LiveTutorViewModel`, and `LiveTutorScreen` to display daily usage for the active model as a bottom-right chip.

## 3. Settings UI & DI
- [x] 3.1 Update `SettingsUiState`, `SettingsViewModel`, and `SettingsScreen` to observe `UsageRepository` and render a dedicated `Usage` section at the bottom showing daily, monthly, and total usage per model.

## 4. Tests & Verification
- [x] 4.1 Add unit tests for `UsageSnapshot` rollover/formatting, `TutorSessionController` usage logging, `LiveTutorViewModel` daily usage state, and `SettingsViewModel` usage state.
- [x] 4.2 Run `.\kotlin.bat test` and `.\kotlin.bat check` and confirm all checks pass.
