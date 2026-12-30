# PRISM install record

Written for this repository's install (not cardigan-mobile's). PRISM
1.2.0+7bf4e08258d0, copied from `philipplackner/cardigan-mobile@dev/.prism`
plus its root `./prism`/`./prism.cmd` launchers, then adapted to this
Amper/Kotlin Toolchain project. Every value below was detected, answered by
the project owner ("install it for this opencode project; linter: ktlint"),
or measured. Nothing was guessed.

## What was detected

Project type: **Amper (Kotlin Toolchain 0.15.0), KMP + Android app** — no Gradle.

- Modules (folders holding `module.yaml`): `shared` (`kmp/lib`), `androidApp` (`android/app`).
- `baseBranch`: `master` (the only local/remote branch; resolves).
- Java 21, Python 3.12, Git for Windows `sh.exe` present.
- OpenCode v2.6.7 is the agent harness. PRISM upstream supports Claude Code,
  Cursor, Codex, Copilot and Antigravity — not OpenCode — so `prism.yml` has
  no `harness:` key and the doctor's harness line reads "no harness adapter
  selected". The adapter for this repo is the local plugin (below).

## The linter: ktlint

- ktlint **1.7.1 CLI**, pinned and SHA-256-checked by
  `.prism/recipes/ktlint.sh`, jar cached in `build/prism/ktlint/` (gitignored).
  There is no Gradle ktlint plugin in an Amper build, so the CLI is the tool.
- Style in `.editorconfig`: `ktlint_code_style = intellij_idea`, 4-space
  indent, 8-space continuation — the Android Studio style this code is
  formatted in. Measured on real sources (`shared/src`, `shared/src@android`,
  `shared/src@ios`, `androidApp/src`): `ktlint_official` = 3,323 findings,
  `android_studio` = 8,683 (incl. generated `build/` sources), `intellij_idea` = 405.
- Three rules disabled in `.editorconfig`, each conflicting with a documented
  project convention: `function-naming` (Compose `@Composable` PascalCase),
  `function-signature` (Android Studio puts the body on the next line),
  `package-name` (`core/presentation/design_system` per AGENTS.md).
- Remaining **152 findings baselined** in `ktlint-baseline.xml` (worst:
  65 indent, 37 trailing-comma-on-call-site). They do not block; a new finding
  of the same rule does. Burn down with `./prism baseline group`.

## Gates

| Gate | Steps |
|---|---|
| edit | ktlint: `--format` fix, then check the edited file |
| turn | ktlint (baselined, with proof), `./kotlin.bat check` |
| commit | ktlint, `./kotlin.bat check`, `./kotlin.bat test` |
| push | ktlint, `./kotlin.bat check`, `./kotlin.bat test` |

Posture: everything enforces. No coverage section (no coverage tool is
configured in this Amper build yet).

## The OpenCode adapter

`.opencode/plugins/prism/index.ts` (OpenCode V2 plugin API) translates
OpenCode events into the canonical payloads the gate scripts in
`.prism/verify/` read, and calls them directly:

- edit/write/patch tool → `edit-gate.sh` after the tool; a finding throws back to the agent.
- shell `git commit`/`git push` → `push-gate.sh` before the tool; a failure throws and denies.
- `session.idle` → `stop-gate.sh`; a failure re-prompts the session (max 3 blocks, the gate's own budget).
- permission `evaluate` → escalates edits of protected paths to `ask`.

Verified live in-session: editing a canary file with a `standard:filename`
violation returned the ktlint finding as a tool error; a clean edit passed.

## On-ramp: what blocks from today

ktlint enforces with the 152-finding baseline recorded. `check` and
`unit tests` enforce outright (both pass on the current tree). Negative test
per `.prism/VERIFY.md`: a planted new ktlint finding (`PrismCanary.kt`,
class/file-name mismatch) was reported and blocked the turn gate (exit 2);
after fixing it, `PASS — ktlint, check`.

## Caveats (doctor, 3 warnings)

- No upstream harness: the doctor cannot see the OpenCode plugin, so its
  "nothing runs automatically" and "protected files not protected" lines
  refer to the upstream harness list only. The plugin above does both.
- `not proven live`: only `turn/ktlint` carries a `proof`. Add proofs to the
  other steps if wanted (`.prism/CONFIG.md`).
- B2 caveat on ktlint: its baseline is line-sensitive — adding a blank line
  above a baselined finding revives it (measured by the doctor). Fix such
  findings in the file you touched; see `.prism/CONTRACTS.md`.

## The doctor

`PASS — 15 checks, 3 warnings.` (warnings: the three caveats above).
Re-run any time with `.\prism.cmd doctor`.
