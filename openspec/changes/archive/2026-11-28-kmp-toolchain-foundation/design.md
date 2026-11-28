# Design

## Context

See `proposal.md` for motivation and scope.

The repository was initialized from a JetBrains Kotlin Toolchain (`0.14.0`) KMP template with:
- `project.yaml` referencing `androidApp`, `iosApp`, and `shared`.
- `shared/module.yaml` (`kmp/lib`, platforms `[ android, iosArm64, iosSimulatorArm64 ]`) containing only Compose Multiplatform and AndroidX Lifecycle dependencies, plus template `App.kt`, `Greeting.kt`, `Platform.kt`, `Platform.android.kt`, `Platform.ios.kt`, and `Platform*Test.kt`.
- `androidApp/module.yaml` (`android/app`, namespace/applicationId `de.franzsw.ststutor`) with `MainActivity.kt` calling `App()`.
- `iosApp/` containing template `module.yaml`, Swift/Kotlin entry points, and an Xcode project.
- A partially implemented `shared/src/core/presentation/design_system/` (theme and components) that the foundation retains as the shared design system.

## Goals / Non-Goals

**Goals:**
- Keep Kotlin Toolchain (`project.yaml`, `module.yaml`, `libs.versions.toml`) as the sole build system with zero Gradle files.
- Establish a **feature-based folder structure with no separate modules**: `shared/src/<feature>/{presentation,domain,data}/` per feature plus `shared/src/core/` for shared code, all inside the single `shared` (`kmp/lib`) module.
- Declare and verify Compose Multiplatform, Kotlin Coroutines, Kotlinx Serialization, Kotlinx Datetime, Ktor client base, and Navigation 3 in `shared/module.yaml` and `libs.versions.toml`.
- Provide Koin (DSL only, no annotations) with a skeleton `appModule` and Android host wiring.
- Keep `androidApp/` minimal, launching `de.franzsw.ststutor.App()`.
- Reduce `iosApp/` to an empty placeholder directory with only `iosApp/README.md`, without breaking `.\kotlin.bat build`, `.\kotlin.bat check`, or `.\kotlin.bat test`.
- Provide a Navigation 3 object-based 3-tab shell (`NavDisplay` + bottom `NavigationBar`) with placeholder screens per feature.

**Non-Goals:**
- Audio capture/playback, SQLite database, encrypted Keystore storage, or xAI/Grok voice provider implementations.
- Platform-specific Ktor HTTP engines (e.g., OkHttp/Darwin) or WebSocket session plumbing — only `ktor-client-core` is added in this foundation.
- Sub-screen nested graphs beyond the 3 top-level tab destinations (Navigation 3 back-stack supports them later).
- Splitting features into separate Kotlin Toolchain modules (no `feature:livetutor` etc. modules in this foundation).
- Annotation-based Koin (`@KoinViewModel`, `@Single`, KSP/Koin annotation processing) — DSL (`module { … }`) only.
- Per-feature Koin bindings and ViewModels (only the empty `appModule` skeleton).
- Compiling or running an iOS app binary.

## Decisions

### 1. Workspace module list and iOS placeholder handling
- **Decision**: Remove all template files from `iosApp/` (including `iosApp/module.yaml`, `iosApp/src/`, and `iosApp/module.xcodeproj/`), add `iosApp/README.md` noting that iOS support is deferred, and remove `iosApp` from `project.yaml` so `project.yaml` lists only `androidApp` and `shared`. Keep `shared/module.yaml` as `type: kmp/lib` with `platforms: [ android, iosArm64, iosSimulatorArm64 ]` and remove template `expect/actual` `Platform` files so `shared/src@ios/` stays an empty placeholder (tracked with `.gitkeep`).
- **Rationale**: Kotlin Toolchain requires every entry in `project.yaml`'s `modules:` list to contain a valid `module.yaml`. Removing `iosApp` from `project.yaml` allows `iosApp/` to contain *only* `README.md` while `shared/` retains its KMP library structure and `src@ios/` source set for future iOS enablement.
- **Alternatives considered**:
  - Keeping `iosApp/module.yaml` in `iosApp/`: rejected because it conflicts with the requirement that `iosApp/` contain only a brief `README.md`.
  - Restricting `shared/module.yaml` to `platforms: [ android ]`: rejected as default because keeping iOS targets in `shared` preserves KMP common-code discipline (`src/` cannot accidentally import Android APIs). Note: if Kotlin Toolchain `0.14.0` on Windows cannot resolve iOS targets during `check`, see Risks below.

### 2. Core dependency configuration in `libs.versions.toml` and `shared/module.yaml`
- **Decision**: Pin versions in `libs.versions.toml` and reference them via `$libs.*` in `shared/module.yaml`:
  - **Compose Multiplatform**: retain existing `$compose.runtime`, `$compose.foundation`, `$compose.material3`, `$compose.ui`, `$compose.components.resources`, `$compose.preview`, `$compose.hotReload.runtimeApi`, `$libs.androidx.lifecycle.viewmodel.compose`, `$libs.androidx.lifecycle.runtime.compose`, and `$compose.uiTooling` (`dependencies@android`).
  - **Kotlin Coroutines**: `org.jetbrains.kotlinx:kotlinx-coroutines-core` in `dependencies`, and `org.jetbrains.kotlinx:kotlinx-coroutines-test` in `test-dependencies`.
  - **Kotlinx Serialization**: enable `settings.kotlin.serialization: json` in `shared/module.yaml` (Kotlin Toolchain's built-in shorthand that enables the Kotlin serialization compiler plugin and adds `kotlinx-serialization-json`), and declare `org.jetbrains.kotlinx:kotlinx-serialization-core` explicitly for Navigation 3 `@Serializable` route keys.
  - **Kotlinx Datetime**: `org.jetbrains.kotlinx:kotlinx-datetime` in `dependencies`.
  - **Ktor client base**: `io.ktor:ktor-client-core` in `dependencies`.
  - **Navigation 3**: `org.jetbrains.androidx.navigation3:navigation3-ui` (JetBrains KMP artifact) in `dependencies`. `lifecycle-viewmodel-navigation3` and ViewModel nav-entry decorators are deferred until the first ViewModel (see Decision 4).
  - **Koin**: `io.insert-koin:koin-core`, `io.insert-koin:koin-compose`, `io.insert-koin:koin-viewmodel`, `io.insert-koin:koin-compose-viewmodel` in `shared` `dependencies`; `io.insert-koin:koin-android` in `androidApp` `dependencies` (for `androidContext`).
- **Rationale**: Uses Kotlin Toolchain's native catalog (`$libs.*`) and built-in settings (`settings.kotlin.serialization: json`), keeps all core libraries available to `shared/src/` common code, and avoids adding unused engines or feature-specific dependencies. The JetBrains KMP Navigation 3 artifact (`org.jetbrains.androidx.navigation3:navigation3-ui`) is required in `shared/` — the Android-only `androidx.navigation3:*` artifacts must not be used there.
- **Alternatives considered**:
  - Adding Ktor OkHttp/WebSockets/ContentNegotiation now: deferred to the provider integration proposal to keep the foundation minimal.
  - Adding `material-icons-extended`: avoided to keep dependency footprint small; lightweight vector XML icons in `shared/composeResources/drawable/` (or simple Material 3 labels/icons) suffice for the 3 top-level tabs and exercise Compose Multiplatform resources.

### 3. Feature-based folder structure (no separate modules)
- **Decision**: Organize `shared/src/` by feature first, then layer within each feature — as folders/packages inside the single `shared` module, **not** as new Kotlin Toolchain modules. Feature folders sit directly under `shared/src/` (no wrapping `feature/` level):
  ```
  shared/src/
    App.kt                                   (package de.franzsw.ststutor — root composable)
    livetutor/
      presentation/                        (screens, ViewModels, navigation entries)
      domain/                              (models, repository interfaces, tutor rules)
      data/                                (repository implementations, DTOs, mappers, providers)
    vocabulary/
      presentation/
      domain/
      data/
    settings/
      presentation/
      domain/
      data/
    core/
      presentation/
        design_system/                       (existing theme + components — retained)
        navigation/                          (NavKey routes, NavBackStack helpers, shell chrome)
      di/
        AppModule.kt                         (Koin appModule skeleton)
  shared/src@android/.gitkeep                 (Android platform implementations)
  shared/src@ios/.gitkeep                     (empty iOS placeholder)
  ```
  Package names mirror folders in lowercase (`de.franzsw.ststutor.livetutor.presentation`, etc.). Empty layers are tracked with `.gitkeep` until features land.
- **Rationale**: Feature-first folders match how STSTutor grows (tutor/vocabulary/settings vertical slices), keep each feature's layers co-located for review, and reuse the existing `core/presentation/design_system/` layout. Because these are packages, not modules, a future split into separate modules requires no package renames.
- **Boundary rules (enforced by review, not by the build)**:
  - `presentation` → depends on its feature's `domain` (never on `data` directly or another feature).
  - `data` → implements its feature's `domain` interfaces (never on `presentation`).
  - `domain` → depends only on `core` common contracts (never on `data`, `presentation`, vendor protocols, or platform APIs).
  - Features never import another feature's code; shared behavior moves to `core/`.
  - Cross-feature navigation uses callbacks passed from the app shell (`App.kt`), never direct key/screen imports.
- **Alternatives considered**:
  - Flat layer folders (`domain/`, `data/`, `ui/` at `shared/src/` root): rejected — superseded by the feature-based structure requested for this foundation.
  - One Kotlin Toolchain module per feature/layer now: rejected — adds module/churn overhead before feature contracts exist; folders achieve the same package boundaries with zero new modules.
  - Per-feature `data` vs. shared `core/data`: each feature owns its `data` folder now; code used by 2+ features is promoted to `core/` when that happens.

### 4. Navigation 3 object-based shell (3 top-level tabs)
- **Decision**: Model the three top-level destinations as Navigation 3 object routes — **not** an enum/custom state shell and **not** Navigation 2:
  ```kotlin
  @Serializable sealed interface AppRoute : NavKey
  @Serializable data object LiveTutorRoute : AppRoute
  @Serializable data object VocabularyRoute : AppRoute
  @Serializable data object SettingsRoute : AppRoute
  ```
  Routes live in `core/presentation/navigation/` (shared app chrome, no feature code needed to define them). Each feature exposes one entry builder as an `EntryProviderScope<NavKey>` extension in its `presentation` package (`livetutorEntries(backStack)`, `vocabularyEntries(backStack)`, `settingsEntries(backStack)`), each contributing `entry<LiveTutorRoute> { LiveTutorPlaceholderScreen() }` etc.
  `App.kt` wires everything:
  - `rememberNavBackStack(navConfig, LiveTutorRoute)` where `navConfig` is a `SavedStateConfiguration` registering `polymorphic(NavKey::class) { subclassesOfSealed() }` (required for process-death restore on non-JVM targets; the reflection-only overload is not used).
  - `NavDisplay(backStack, onBack = { backStack.removeLastOrNull() }, entryProvider = entryProvider { livetutorEntries(backStack); vocabularyEntries(backStack); settingsEntries(backStack) })` inside a Material 3 `Scaffold` with a bottom `NavigationBar`.
  - Tab selection replaces the stack with the selected top-level route (e.g. `backStack.clear(); backStack.add(LiveTutorRoute)`); reselecting the active tab is a no-op. Internal `onBack` always handles system back/gesture.
  - `ui/`/`app-navigation-shell` spec terms updated: destinations are `NavKey` objects, switching is back-stack mutation, not state-field assignment.
- **Rationale**: Navigation 3 is the type-safe, KMP-compatible standard for this project (per the Navigation 3 skill): `@Serializable` keys survive configuration change and process death via `rememberNavBackStack`, `NavDisplay`/`entryProvider` fits flat top-level tabs plus future sub-screens without a graph rewrite, and per-feature entry builders keep features decoupled (App assembles them; features never import each other). Object routes (no parameters) are correct for the three placeholder tabs; parameterized sub-screens later use `data class` keys.
- **Alternatives considered**:
  - Hand-rolled `AppDestination` enum + `AppNavigationState` (previous draft): rejected — no back-stack semantics, no process-death restoration, and goes against the Navigation 3 requirement.
  - Navigation 2 (`NavController`, `NavHost/NavGraphBuilder`, `composable<T>`, `toRoute()`): rejected — not chosen for this project; Navigation 3 only.
  - Per-feature sealed key hierarchies now (one sealed interface per feature): deferred — a single sealed `AppRoute` suffices for 3 placeholder tabs; features add their own sub-hierarchies when sub-screens land.

### 5. Koin dependency injection (DSL only, no annotations)
- **Decision**: Koin via Kotlin DSL `module { … }` definitions only — **no annotations, no KSP/Koin annotation processing** (`@KoinViewModel`, `@Single`, etc. are prohibited in this foundation):
  - `shared/src/core/di/AppModule.kt` defines `val appModule = module { /* no bindings yet */ }` as the assembly skeleton. Future features add `<feature>DataModule` / `<feature>PresentationModule` values in their `data`/`presentation` packages using constructor-reference forms first (`singleOf(::Impl) { bind<Interface>() }`, `viewModelOf(::ViewModel)`, `factoryOf(::Impl)`) and lambda forms (`single { … }`, `viewModel { … }`) only when constructor injection is insufficient.
  - Koin is started in the Android host (`androidApp`), never in `shared` common code:
    ```kotlin
    startKoin {
        androidContext(this@MainActivity)
        modules(appModule)
    }
    ```
    before hosting `App()`. `shared` never calls `androidContext`.
  - Compose Root composables for future features inject ViewModels with `koinViewModel()` at the Root level only; ViewModels are never passed down the composable tree.
  - Assembly rule for future features: feature Koin modules are *defined* in the feature package but *registered* only in the host (`startKoin { modules(...) }`).
- **Rationale**: Koin DSL gives the module-wiring discipline (constructor-owned dependencies, single test seam) without annotation processing or codegen, keeping the Kotlin Toolchain build simple and KMP-friendly. Starting Koin in `androidApp` keeps the shared module platform-neutral and mirrors how `App()` itself is hosted.
- **Alternatives considered**:
  - Koin annotations now: rejected — adds KSP/annotation processing to the build for zero current bindings.
  - Per-feature empty Koin modules in the foundation: rejected — modules with no bindings are noise; the single `appModule` skeleton plus the registration pattern above is enough.

### 6. Unit test setup
- **Decision**: Place shared unit tests in `shared/test/` mirroring the source structure (e.g. `shared/test/core/presentation/navigation/AppRoutesTest.kt`, future `shared/test/livetutor/…`), using `kotlin.test` and `kotlinx-coroutines-test`, removing the template `PlatformTest.kt`, `PlatformAndroidTest.kt`, and `PlatformIosTest.kt`. Test Navigation 3 back-stack behavior (default start route is `LiveTutorRoute`, tab switching installs the selected route, reselecting the active route is a no-op) plus a basic `runTest` coroutine check.
- **Rationale**: Mirrored test folders make it obvious which tests cover which feature/layer, and the back stack is a plain `SnapshotStateList`/`NavBackStack` that can be exercised on the JVM/Android unit test runner without an emulator.

## Risks / Trade-offs

- **[Kotlin Toolchain iOS target compilation on Windows]** → Keeping `iosArm64` and `iosSimulatorArm64` in `shared/module.yaml` works for KMP metadata/Android builds on Windows, and Kotlin Toolchain skips iOS-only tasks that require macOS. If `.\kotlin.bat check` or `.\kotlin.bat test` attempts to run an iOS task that fails on Windows, verify the exact CLI flags or adjust `shared/module.yaml` / document the target check command during implementation.
- **[Library version compatibility with Kotlin Toolchain 0.14.0]** → Newer versions of `kotlinx-coroutines`, `kotlinx-datetime`, `ktor`, Navigation 3 (`org.jetbrains.androidx.navigation3:navigation3-ui`), or Koin may require a specific Kotlin compiler version bundled in Toolchain 0.14.0. Verify resolution and compilation with `.\kotlin.bat build` and `.\kotlin.bat test`, pinning compatible stable releases in `libs.versions.toml`.
- **[Folder-only boundaries are not compiler-enforced]** → Feature packages (not modules) cannot mechanically prevent cross-feature imports or `data`-in-`presentation` dependencies. Mitigation: document the boundary rules in Decision 3, keep them in `AGENTS.md` §3, and enforce in review; optionally split into modules later if violations appear.
- **[Navigation 3 KMP serialization pitfalls]** → Omitting the `SavedStateConfiguration` polymorphic registration compiles on Android but crashes on restore on non-JVM targets and breaks process-death restoration. Mitigation: always use `rememberNavBackStack(navConfig, LiveTutorRoute)` with every `NavKey` subtype registered (`subclassesOfSealed()`), and cover the back-stack behavior with unit tests.
- **[Koin start location]** → `startKoin { androidContext(...) }` must run in `androidApp` before `App()` composes; calling it inside `shared` common code would not compile or would lack a Context. Mitigation: keep the call in the Android host and cover it via the `androidApp` build check; Koin modules themselves stay in `shared/src/core/di/`.
