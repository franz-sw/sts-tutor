# Proposal

## Why

The repository currently contains a stock JetBrains Kotlin Toolchain KMP template with demo greeting code, an active iOS app scaffold, and none of STSTutor's core dependencies, feature-based package structure, or navigation shell. Establishing a clean, Android-first KMP foundation now ensures every subsequent feature (voice tutoring, vocabulary tracking, settings, and provider integrations) builds on the intended Kotlin Toolchain workspace, dependency graph, and app shell without Gradle drift or template boilerplate.

## What Changes

- Reconfigure the Kotlin Toolchain workspace (`project.yaml`, `libs.versions.toml`, and module manifests) to use Kotlin Toolchain exclusively with zero Gradle files.
- Reshape `shared/` (`kmp/lib`) into a **feature-based folder structure with no separate modules** — feature folders are packages inside the single `shared` module, not new Kotlin Toolchain modules. Each feature owns a full layer stack under one folder:
  - `shared/src/livetutor/{presentation,domain,data}/`
  - `shared/src/vocabulary/{presentation,domain,data}/`
  - `shared/src/settings/{presentation,domain,data}/`
  - `shared/src/core/presentation/design_system/` — shared theme/components (already present) and shared presentation utilities.
  - `shared/src/core/di/` — Koin app module skeleton.
  - Package names under `de.franzsw.ststutor.livetutor.*` (resp. `vocabulary.*`, `settings.*`) and `de.franzsw.ststutor.core.*`; `shared/src/App.kt` remains the root composable. Feature folders sit directly under `shared/src/` — there is no wrapping `feature/` level.
- Configure core dependencies in `shared/module.yaml` and `libs.versions.toml`: Compose Multiplatform, Kotlin Coroutines, Kotlinx Serialization, Kotlinx Datetime, Ktor client base (`ktor-client-core`), and Navigation 3 (`org.jetbrains.androidx.navigation3:navigation3-ui`, KMP artifact).
- Add **Koin for dependency injection (DSL only, no annotations)**: `koin-core`, `koin-compose`, `koin-viewmodel`, and `koin-compose-viewmodel` in `shared`, and `koin-android` in `androidApp` for the Android host. Define a skeleton `AppModule` (`core/di/AppModule.kt`) with no feature bindings yet; start Koin from the Android host (`androidApp`) via `startKoin { androidContext(...); modules(appModule) }`. No `@Koin*` annotations, no KSP/Koin annotation processing, and no per-feature Koin modules in this foundation.
- Keep `androidApp/` (`android/app`) as a minimal Android application host launching the shared Compose Multiplatform root UI (`App()`).
- Replace the generated `iosApp/` template files with an intentionally empty placeholder directory containing only a brief `README.md` noting that iOS support is deferred, and remove `iosApp` from active `project.yaml` modules so builds and checks succeed without an iOS module manifest.
- Implement a clean Compose Multiplatform app navigation shell with **Navigation 3 (object-based, type-safe routes)** and three top-level destinations, each rendering its feature's placeholder screen from that feature's `presentation` package:
  1. **Live Tutor** (`LiveTutorRoute`, default home screen)
  2. **Vocabulary** (`VocabularyRoute`)
  3. **Settings** (`SettingsRoute`)

  Routes are `@Serializable data object`s implementing Navigation 3's `NavKey` under a sealed `AppRoute` hierarchy (`core/presentation/navigation/`), navigated by pushing/trimming a `rememberNavBackStack`-owned `NavBackStack` and rendered via `NavDisplay` + `entryProvider { … }` with one `EntryProviderScope<NavKey>` entry builder per feature (`livetutorEntries`, `vocabularyEntries`, `settingsEntries`), assembled in `app`. Navigation 2 (`NavController`/`NavHost`) and enum/manual state-only shells are not used.
- Establish a basic unit test setup under `shared/test/` mirroring the feature folders (e.g. `shared/test/core/presentation/navigation/`), runnable via Kotlin Toolchain (`.\kotlin.bat test` / `.\kotlin.bat check`) covering the Navigation 3 back-stack behavior (start route, tab switching, reselection no-op).
- **Explicitly out of scope**: Audio capture/playback, local SQLite database, encrypted settings storage, AI/speech-to-speech provider implementations, per-feature Koin bindings/ViewModels, and any splitting of features into separate Kotlin Toolchain modules.

## Capabilities

### New Capabilities
- `project-foundation`: Kotlin Multiplatform workspace layout, feature-based folder structure (no separate modules), Kotlin Toolchain configuration, core shared dependency declarations (including Koin DSL-only DI skeleton), Android host entry point, deferred iOS placeholder, and runnable unit test setup.
- `app-navigation-shell`: Top-level Compose Multiplatform navigation shell managing the three primary app destinations (`Live Tutor`, `Vocabulary`, and `Settings`) with placeholder screens.

### Modified Capabilities
<!-- None — this is the initial foundation change. -->

## Impact

- **Build & Workspace**: `project.yaml`, `libs.versions.toml`, `shared/module.yaml`, `androidApp/module.yaml` (adds Koin artifacts: `koin-core`, `koin-compose`, `koin-viewmodel`, `koin-compose-viewmodel` in `shared`; `koin-android` in `androidApp`).
- **Shared Module (`shared/`)**: Replaces template `App.kt`, `Greeting.kt`, `Platform.kt`, `Platform.android.kt`, `Platform.ios.kt`, and template tests with the feature-based `{livetutor,vocabulary,settings}/{presentation,domain,data}/` and `core/{presentation/design_system,presentation/navigation,di}/` structure (feature folders directly under `shared/src/`), the Navigation 3 shell (object routes, `NavDisplay`/`entryProvider`, back stack), the Koin `appModule` skeleton, and unit tests. Existing `core/presentation/design_system/` files are retained.
- **Android Host (`androidApp/`)**: `MainActivity.kt` continues hosting the shared `App()` composable from `de.franzsw.ststutor`, plus initializes Koin (`startKoin` with `androidContext` and `appModule`) before hosting the UI.
- **iOS Placeholder (`iosApp/`)**: Removes template `module.yaml`, Swift/Kotlin/Xcode scaffold files, and adds `iosApp/README.md`.
- **External Dependencies**: Adds `kotlinx-coroutines-core`, `kotlinx-coroutines-test`, `kotlinx-serialization-json`, `kotlinx-serialization-core`, `kotlinx-datetime`, `ktor-client-core`, Navigation 3 (`org.jetbrains.androidx.navigation3:navigation3-ui`), and Koin (`koin-core`, `koin-compose`, `koin-viewmodel`, `koin-compose-viewmodel`, `koin-android`) (plus Kotlin serialization compiler plugin configuration in `shared/module.yaml`).
- **Documentation**: `AGENTS.md` §3 layer-boundary description is superseded by the feature-based structure and updated during implementation.
