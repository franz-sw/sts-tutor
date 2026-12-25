# project-foundation Specification

## Purpose

Defines the Kotlin Multiplatform project layout, JetBrains Kotlin Toolchain build configuration, feature-based folder structure (no separate modules), core shared dependency baseline (including Koin DSL-only DI skeleton and Navigation 3), Android host integration, deferred iOS placeholder, and runnable unit test setup for STS Tutor.

## Requirements

### Requirement: Exclusive Kotlin Toolchain build configuration
The project SHALL be configured exclusively with JetBrains Kotlin Toolchain manifests (`project.yaml`, per-module `module.yaml`, and `libs.versions.toml`) and MUST NOT contain Gradle build files (`build.gradle`, `build.gradle.kts`, `settings.gradle`, `settings.gradle.kts`, `gradlew`, or `gradlew.bat`).

#### Scenario: Workspace verification succeeds without Gradle
- **WHEN** the developer runs the Kotlin Toolchain build and check commands on the repository
- **THEN** the workspace builds and passes verification using `project.yaml` and `module.yaml` with zero Gradle files present in the repository

### Requirement: KMP module layout with Android host and deferred iOS placeholder
The workspace SHALL provide a `shared/` library module (`kmp/lib`) with `src/` organized by feature (see next requirement), `src@android/`, and an empty `src@ios/` placeholder; an `androidApp/` application module (`android/app`) launching the shared Compose Multiplatform root UI; and an `iosApp/` placeholder directory containing only a `README.md` documenting that iOS support is deferred.

#### Scenario: Android application launches shared root UI
- **WHEN** the `androidApp` module is built and launched on Android
- **THEN** the host activity renders the shared Compose Multiplatform root UI provided by `shared`

#### Scenario: iOS placeholder does not block Android or shared builds
- **WHEN** the developer runs Kotlin Toolchain build or check commands on the workspace
- **THEN** `iosApp/` contains only `README.md`, `shared/src@ios/` contains no active iOS implementation files, and the workspace builds cleanly without requiring Xcode or macOS

### Requirement: Feature-based folder structure without separate modules
The `shared` module SHALL organize source code by feature first, then layer — `shared/src/livetutor/{presentation,domain,data}/`, `shared/src/vocabulary/{presentation,domain,data}/`, and `shared/src/settings/{presentation,domain,data}/` (feature folders directly under `shared/src/`, with no wrapping `feature/` level) — with shared code under `shared/src/core/` (`core/presentation/design_system/`, `core/presentation/navigation/`, `core/di/`). These SHALL be folders/packages inside the single `shared` module; the foundation MUST NOT add separate Kotlin Toolchain modules for features or layers. Package names SHALL mirror folder paths in lowercase under `de.franzsw.ststutor.livetutor.*`, `de.franzsw.ststutor.vocabulary.*`, `de.franzsw.ststutor.settings.*`, and `de.franzsw.ststutor.core.*`. Empty layers SHALL be tracked with `.gitkeep`. Existing `shared/src/core/presentation/design_system/` content SHALL be retained.

#### Scenario: Feature folders exist inside the single shared module
- **WHEN** the repository source tree is inspected after the foundation change is applied
- **THEN** `shared/src/livetutor/`, `shared/src/vocabulary/`, and `shared/src/settings/` each contain `presentation/`, `domain/`, and `data/` folders under `shared/src/` (and no `shared/src/feature/` level exists), and no new Kotlin Toolchain module (no additional `module.yaml`) exists for any feature or layer

#### Scenario: Feature package boundary rules hold
- **WHEN** shared source code is inspected after the foundation change is applied
- **THEN** no feature `presentation` code depends on `data` or another feature, no `domain` code depends on `data`, `presentation`, or vendor/protocol APIs, and shared code used by more than one feature lives under `core/`

### Requirement: Core shared dependencies configured in module manifest
The `shared` module manifest SHALL declare Compose Multiplatform, Kotlin Coroutines, Kotlinx Serialization (core + JSON), Kotlinx Datetime, Ktor client base, and Navigation 3 (`org.jetbrains.androidx.navigation3:navigation3-ui`) as shared dependencies managed through Kotlin Toolchain and `libs.versions.toml`.

#### Scenario: Shared module compiles with core dependencies available
- **WHEN** the `shared` module is compiled via Kotlin Toolchain
- **THEN** Compose Multiplatform, Kotlin Coroutines, Kotlinx Serialization, Kotlinx Datetime, Ktor client base, and Navigation 3 APIs resolve and compile in common shared code

### Requirement: Koin dependency injection without annotations
The project SHALL use Koin with Kotlin DSL `module { … }` definitions only. The `shared` module SHALL provide a skeleton `appModule` in `shared/src/core/di/` with no feature bindings; the `androidApp` host SHALL start Koin via `startKoin { androidContext(...); modules(appModule) }` before hosting `App()`. Koin annotation processing (`@KoinViewModel`, `@Single`, `@Factory`, `@Scope`, `koin-annotations`, KSP) SHALL NOT be used, and `shared` common code SHALL NOT call `androidContext`.

#### Scenario: Koin initializes from the Android host without annotations
- **WHEN** the Android app is launched
- **THEN** Koin starts from `androidApp` with the shared `appModule`, the root UI renders, and no Koin annotation processing was required to build the app

#### Scenario: No annotation-based Koin in the foundation
- **WHEN** the repository source tree and module manifests are inspected
- **THEN** no `@KoinViewModel`/`@Single`/`@Factory`/`@Scope` annotations or Koin annotation-processing configuration exist, and no per-feature Koin bindings exist

### Requirement: Runnable unit test setup via Kotlin Toolchain
The `shared` module SHALL include a unit test setup executable through the Kotlin Toolchain test command (`.\kotlin.bat test` / `./kotlin test`). Test folders SHALL mirror the source structure (e.g. `shared/test/core/presentation/navigation/`, `shared/test/livetutor/...`).

#### Scenario: Unit test suite executes and passes
- **WHEN** the developer runs the Kotlin Toolchain test command
- **THEN** the shared unit test suite executes and reports all tests passing

### Requirement: Foundation scope excludes runtime feature subsystems
The foundation setup MUST NOT implement audio capture or playback, local database persistence, encrypted settings storage, speech-to-speech AI provider integrations, per-feature Koin bindings, ViewModels, or feature runtime screens beyond placeholder content.

#### Scenario: No premature feature subsystems in foundation
- **WHEN** the repository source tree is inspected after the foundation change is applied
- **THEN** no audio engine, SQLite database, encrypted storage, vendor AI provider implementations, per-feature Koin bindings, or ViewModels exist in `shared/` or `androidApp/`
