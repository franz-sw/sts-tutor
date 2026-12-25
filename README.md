# STS Tutor

AI language tutor for Android. Real-time voice conversation practice, calibrated to your CEFR level (A1 to C2), with automatic vocabulary tracking and on-screen correction for minor errors.

This README has two parts:

1. [Part 1 — User](#part-1--user): install and use the app.
2. [Part 2 — Developer](#part-2--developer): build, run, and contribute.

---

## Part 1 — User

### What it does

- Conducts voice conversations in your selected target language.
- Adapts difficulty to your CEFR level (A1, A2, B1, B2, C1, C2).
- Tracks unknown words you encounter and prompts you to use each tracked word 3 times, then moves it to spaced maintenance review.
- Corrects major errors verbally during the conversation.
- Corrects minor errors with an on-screen card in your native language (what was wrong, the correct form, a brief explanation) without interrupting the conversation.

### Download

APK builds are published on the **Releases** page of this repository.

1. Go to the **Releases** page of this repository.
2. Download the latest APK (for example `STSTutor-1.0.apk`) from the release assets.
3. Install the APK on your Android device.

If Android blocks the install: open Settings > Security, allow installs from your browser or file manager, then retry the install.

No account is required. Voice sessions use your own provider key (see Next steps).

### Next steps after install

1. **Bring your own API key.** STS Tutor uses the xAI Grok voice model (`grok-voice-3.0`). Enter your own xAI API key in the app settings. The key is stored encrypted on your device (Android Keystore). No key is bundled with the app.
2. **Select your languages.** Set your target language (the language you practice) and your native language (the language used for on-screen corrections).
3. **Select your CEFR level.** Choose A1 to C2. The tutor calibrates vocabulary and grammar to this level.
4. **Grant microphone permission.** Allow RECORD_AUDIO when prompted on the first session start. Without it, no session can start.

### How to use

1. Open **Live Tutor** and press **Start Session**.
2. Speak with the tutor. You can interrupt the tutor by speaking over it, or press **Stop Speaking** to stop the tutor immediately.
3. If you meet an unknown word, the tutor explains it (target language first, your native language if needed) and saves it automatically.
4. To end the session, press **End Session**. The app records your session time for daily usage totals.

Notes:

- An internet connection is required for every session. Audio is streamed in real time to the provider.
- API usage is billed by the provider under your key. Keep your session length in mind for costs.
- Vocabulary and settings stay on your device (local database). Nothing is synced to a server account.

### Troubleshooting

| Problem | Action |
| --- | --- |
| "API key is missing" | Enter a valid key in Settings, then retry. |
| "Microphone permission denied" | Allow microphone access in system settings, then retry. If you checked "Do not ask again", enable it from Android Settings > Apps > STS Tutor > Permissions. |
| No audio / no reply | Check internet connection, then retry the session. A dropped connection ends the session; start a new session to reconnect. |
| App will not install | Re-download the latest APK from Releases and allow unknown-source installs (see Install). |

To report a problem, open an issue in this repository and include: device model, Android version, app version, and steps to reproduce.

---

## Part 2 — Developer

### Overview

- **Platform:** Android only (initial development). `iosApp/` and `shared/src@ios/` are empty placeholders for future iOS expansion.
- **Package:** `de.franzsw.ststutor`
- **Build system:** JetBrains Kotlin Toolchain (formerly Amper), configured via `project.yaml`, per-module `module.yaml`, and `libs.versions.toml`. Do not add Gradle files or convert to Gradle.
- **Language & libs:** Kotlin, Coroutines, Flow, `kotlinx.serialization`, `kotlinx.datetime`, Ktor Client (WebSockets), Compose Multiplatform, Navigation 3, Koin, Room, DataStore.
- **AI provider:** xAI Grok Voice 3.0 (`grok-voice-3.0`) over WebSocket. Bring-your-own-key: the user's key is user-supplied in settings and stored encrypted on device.

### Prerequisites

- Android device or emulator.
- JDK as required by the Kotlin Toolchain.
- Network access to `wss://api.x.ai` for live sessions.
- An xAI API key for manual testing.

### Project structure

```
project.yaml          Workspace manifest: modules androidApp, shared
libs.versions.toml    Version catalog
shared/               KMP library: core logic, Compose UI, platform code
  src/                Shared code
  src@android/        Android-only code (audio, Keystore, permissions)
  src@ios/            iOS placeholders only (do not expand without a proposal)
  test/, test@android/, test@ios/   Tests
androidApp/           Android entry point (MainActivity, hosts shared)
iosApp/               Empty placeholder (not in project.yaml)
docs/                 Architecture documentation
openspec/             Specifications and change proposals
AGENTS.md             Project rules for contributors and agents
```

Feature layout inside `shared/src/` (folders/packages, not separate modules):

- `livetutor/{presentation,domain,data}/` — live voice tutoring.
- `vocabulary/{presentation,domain,data}/` — vocabulary tracking and reinforcement.
- `settings/{presentation,domain,data}/` — app settings.
- `core/presentation/design_system/` — shared theme and components.
- `core/presentation/navigation/` — Navigation 3 routes and app shell.
- `core/di/` — Koin `appModule` assembly.

Package names mirror folders in lowercase (`de.franzsw.ststutor.livetutor.*`). Do not create a new toolchain module per feature or per layer.

### Build, run, and test

The repo root contains self-bootstrapping wrappers (`kotlin.bat` on Windows, `kotlin` on macOS/Linux). They download the pinned toolchain on first use; no separate install is required.

```bat
:: Windows
.\kotlin.bat check
.\kotlin.bat build
.\kotlin.bat test

:: macOS / Linux
./kotlin check
./kotlin build
./kotlin test
```

Additional commands:

```bat
.\kotlin.bat run -m androidApp     :: Run the Android app
.\kotlin.bat test -m shared        :: Run tests for one module
```

Useful flags: `.\kotlin.bat check --write` to apply formatting fixes.

### Architecture rules

Layer boundaries inside each feature folder:

- `presentation/` — Compose screens, ViewModels, navigation entries. Depends on its feature's `domain` only. Never `data`, never another feature.
- `domain/` — provider-agnostic interfaces and tutoring logic. Depends only on `core` common contracts. Must not import vendor protocols, `data`, `presentation`, or platform APIs.
- `data/` — concrete providers, local SQLite database, encrypted settings. Implements its feature's `domain` interfaces.

Additional rules:

- Features never import another feature's code. Shared code used by 2+ features moves to `core/`. Cross-feature navigation uses callbacks from the app shell.
- Dependency injection: Koin Kotlin DSL `module { ... }` only. Never Koin annotations or KSP annotation processing. `shared` common code never calls `androidContext`.
- Navigation: Navigation 3 only (object-based `@Serializable data object : NavKey` routes, `NavBackStack`, `NavDisplay` + `entryProvider`). Never Navigation 2 (`NavController` / `NavHost`).
- Provider abstraction: core logic must never depend directly on xAI/Grok types or payloads. The one concrete provider implementation lives in `livetutor/data/`.
- Never edit generated `build/` output or `iosApp/` beyond keeping it an empty placeholder unless a proposal requests it.

### Domain behaviour (summary)

- Conversations run in the target language, calibrated to the selected CEFR level.
- Unknown words are explained and persisted via a tool call.
- Each tracked word is targeted 3 times with timestamped exposure logs, then moves to spaced maintenance with a cooldown before resurfacing.
- Major errors are corrected verbally. Minor errors produce an on-screen card in the native language and do not interrupt the conversation.

Full details: [docs/speech-to-speech.md](./docs/speech-to-speech.md), [AGENTS.md](./AGENTS.md).

### Contributing

1. Keep changes vertically scoped and testable.
2. Non-trivial changes follow the OpenSpec lifecycle: `proposal.md` -> `specs/` -> `design.md` -> `tasks.md` before implementation (see `openspec/`).
3. Run `.\kotlin.bat check` and `.\kotlin.bat test` before submitting.
4. Do not introduce Gradle files, new modules per feature, Navigation 2, Koin annotations, or vendor dependencies in `domain/`.
5. Open a pull request against `master` with a short description, test evidence, and screenshots for UI changes.

### Release process

- Version and build numbers live in `androidApp/module.yaml` (`versionCode` increments every release; `versionName` is full SemVer `X.Y.Z` without the `v`, e.g. `0.6.0`).
- GitHub release tags are `v`-prefixed SemVer tags (e.g. `v0.6.0`); legacy tags `0.1`–`0.5` were not renamed.
- APKs are published as release assets on the Releases page. Users install from there (see Part 1 — User).
- Signing is configured via `androidApp/keystore.properties` and `androidApp/module.yaml` (`signing: enabled`). Never commit real keys or credentials.

### Links

- Speech-to-speech flow: [docs/speech-to-speech.md](./docs/speech-to-speech.md)
- Project rules: [AGENTS.md](./AGENTS.md)
- Kotlin Toolchain: https://kotlin-toolchain.org/dev/
- Compose Multiplatform: https://kotlinlang.org/compose-multiplatform/
