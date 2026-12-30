# STS Tutor — Agent Instructions

Canonical project context, architecture, domain rules, and workflow conventions for OpenCode and OpenSpec.

## 1. Project Overview

- **What**: AI Language Tutor mobile app (`de.franzsw.ststutor`) built with Kotlin Multiplatform (KMP).
- **Purpose**: Real-time, voice-first language practice calibrated to the user's CEFR level (`A1`–`C2`), with automated vocabulary tracking/reinforcement and non-intrusive visual feedback for minor errors.
- **Target platform**: **Android only** for initial development. The repository preserves a KMP structure with `iosApp/` and `src@ios/` kept as empty/stubbed placeholders for future iOS expansion.

## 2. Build System & Tooling (CRITICAL)

- **Build system**: **JetBrains Kotlin Toolchain (formerly Amper)** configured via `project.yaml`, per-module `module.yaml`, and `libs.versions.toml`.
- **NEVER add Gradle files**: Do not create or introduce `build.gradle`, `build.gradle.kts`, `settings.gradle`, `settings.gradle.kts`, `gradlew`, or convert the project to Gradle.
- **Source-set conventions**: Use Kotlin Toolchain platform source sets:
  - `src/` — shared, platform-agnostic code.
  - `src@android/` — Android-specific implementations.
  - `src@ios/` — iOS placeholder/stubs only (do not expand unless requested).
- **Dependencies & verification**:
  - Manage dependencies in `module.yaml` and `libs.versions.toml`. Never edit generated `build/` output by hand.
  - Verify changes with the Kotlin Toolchain CLI: `.\kotlin.bat check`, `.\kotlin.bat build`, `.\kotlin.bat test` (or `./kotlin` on Unix).

## 3. Tech Stack & Architecture

- **Language & core libs**: Kotlin, Coroutines, Flow, `kotlinx.serialization`, `kotlinx.datetime`.
- **UI**: Compose Multiplatform in `shared/`, launched from `androidApp/` (`MainActivity`).
- **Networking**: Ktor Client (WebSockets for real-time speech-to-speech providers).
- **Module layout**:
  - `project.yaml` — workspace manifest (`androidApp`, `shared`).
  - `shared/` (`kmp/lib`) — all core logic and Compose UI.
  - `androidApp/` (`android/app`) — Android entry point hosting `shared`.
  - `iosApp/` (`ios/app`) — empty placeholder directory (not in `project.yaml`) reserved for future iOS support.
- **Feature-based folder structure inside `shared/src/` (folders/packages, NOT separate modules)** — feature folders sit directly under `src/`, with no wrapping `feature/` level:
  - `livetutor/{presentation,domain,data}/` — live voice tutoring slice.
  - `vocabulary/{presentation,domain,data}/` — vocabulary tracking/reinforcement slice.
  - `settings/{presentation,domain,data}/` — settings slice.
  - `core/presentation/design_system/` — shared Compose theme/components.
  - `core/presentation/navigation/` — Navigation 3 object routes and app shell chrome.
  - `core/di/` — Koin `appModule` assembly skeleton.
  - Package names mirror folders in lowercase (`de.franzsw.ststutor.livetutor.*`, `de.franzsw.ststutor.core.*`). Do NOT create a new Kotlin Toolchain module (`module.yaml`) per feature or per layer.
- **Layer boundaries inside each feature folder**:
  - `presentation/` — Compose screens, ViewModels, navigation entries. Depends on its feature's `domain` only (never `data`, never another feature).
  - `domain/` — provider-agnostic interfaces, tutor rules, vocabulary reinforcement logic. Depends only on `core` common contracts; must not depend on vendor protocols, `data`, `presentation`, or platform APIs.
  - `data/` — concrete speech-to-speech providers, local SQLite database, encrypted settings. Implements its feature's `domain` interfaces.
  - Features never import another feature's code; shared code used by 2+ features moves to `core/`. Cross-feature navigation is via callbacks from the app shell.
- **Dependency injection**: Koin with Kotlin DSL `module { … }` definitions only — never Koin annotations (`@KoinViewModel`, `@Single`, …) or KSP annotation processing. Start Koin in `androidApp` (`startKoin { androidContext(...); modules(appModule, …) }`); `shared` common code never calls `androidContext`.
- **Navigation**: Navigation 3 only (object-based `@Serializable data object : NavKey` routes, `NavBackStack`, `NavDisplay` + `entryProvider`). Never Navigation 2 (`NavController`/`NavHost`).
- **Platform code**:
  - `shared/src@android/` — Android audio capture/playback, Android Keystore encryption, and other Android-only APIs.
  - `shared/src@ios/` — empty/stubbed only for now.

## 4. Domain Rules (Mandatory)

### Speech-to-Speech Provider Abstraction
- Core tutoring logic (feature `domain` and `presentation` folders) must **NEVER** depend directly on xAI/Grok or any vendor-specific protocol/payloads.
- All real-time voice sessions go through provider-agnostic interfaces in the feature's `domain/` folder.
- The first concrete provider lives in a feature `data/` folder (e.g. `livetutor/data/`) and is **xAI Grok Voice 3.0** (`grok-voice-3.0`), configured via app settings (model name + user-supplied BYOK API key stored in encrypted/Keystore-backed storage).

### Pedagogical Behavior
- **Target language & CEFR**: Conversations run in the user's selected target language, calibrated to their selected CEFR level (`A1`–`C2`).
- **Unknown vocabulary**: When the user encounters an unknown word, the tutor explains it (in the target language first, falling back to the user's native language if needed) and persists it via a tool call.
- **Vocabulary reinforcement**:
  - Each tracked word is actively targeted **3 times** in conversation, with each occurrence logged with a timestamp.
  - After 3 logged exposures, the word transitions to **spaced maintenance** with a cooldown delay before resurfacing.
- **Error correction**:
  - **Major errors** (comprehension-blocking or major grammar breakdowns): corrected **verbally** by the tutor in conversation.
  - **Minor errors**: **NOT** interrupted verbally; the model invokes a tool call to display an on-screen visual card in the user's native language containing:
    1. What was wrong
    2. The correct form
    3. A brief explanation

## 5. OpenSpec Workflow Guidelines

- All non-trivial changes follow the OpenSpec lifecycle (`proposal.md` -> `specs/` -> `design.md` -> `tasks.md`) before implementation.
- Keep proposals vertically scoped, testable, and aligned with existing specs in `openspec/`.
- Do not modify `iosApp/` beyond keeping it an empty placeholder unless explicitly requested by a proposal.

## 6. Subagents (OpenCode)

Subagents run on much cheaper models (`openrouter/meta/muse-ember-1.1`), so delegating well-scoped work is encouraged to keep costs low and the primary context focused. Treat delegation as a judgment call: delegate cleanly separable work, and handle quick single-step edits directly.

- **Parallelize independent work**: Spawn multiple subagents concurrently for non-overlapping tasks (e.g., parallel `explore` lookups or `fast` edits to disjoint files). Never write to the same file in parallel.
- **`explore`** (read-only): Codebase research, tracing behavior, and web/docs lookups before editing.
- **`fast`**: Straightforward, well-scoped tasks — boilerplate, mechanical edits, simple fixes, `module.yaml` / `libs.versions.toml` updates, and running Kotlin Toolchain checks (`.\kotlin.bat check`, `.\kotlin.bat build`).
- **`test`**: Writing, updating, and running unit/UI tests and test doubles via `.\kotlin.bat test` / `.\kotlin.bat check`.
- **`review`** (read-only): Reviewing diffs/files for KMP/Kotlin Toolchain rule violations, domain boundary leaks, Compose pitfalls, and missing tests before committing.
- **`commit`** (git-only): Creating commits, pushing branches, and opening pull requests.
- **Primary agent**: Handle complex architecture, non-trivial debugging, ambiguous design decisions, and integration/review of subagent work.

## 7. PRISM Verification (ktlint)

- Gates are defined in `.prism/prism.yml` (every key documented in `.prism/CONFIG.md`); engine in `.prism/verify/`, launcher `./prism` (`.\prism.cmd` on Windows).
- OpenCode adapter `.opencode/plugins/prism/index.ts` runs the edit gate after file edits, the commit/push gate before an agent's `git commit`/`git push`, and the turn gate at session end. Manual equivalents: `.\prism.cmd run turn|commit|push`, `.\prism.cmd doctor`, `.\prism.cmd status`.
- Linter is **ktlint 1.7.1 CLI** via `.prism/recipes/ktlint.sh` (pinned, SHA-checked jar auto-downloaded to `build/prism/ktlint/`; no Gradle plugin exists in this Amper project). Style lives in `.editorconfig` (`intellij_idea`). Pre-existing findings are baselined in `ktlint-baseline.xml` — a *new* finding still blocks.
- Turn gate also runs `.\kotlin.bat check`; commit/push gates add `.\kotlin.bat test`.
- Protected files (`.prism/**`, `prism`, `prism.cmd`, `.editorconfig`, `ktlint-baseline.xml`, `.opencode/plugins/prism/**`): the agent asks before editing them. Never loosen a gate to make a check pass — fix the code, or burn the baseline down (`.\prism.cmd baseline group`, then `promote`).
