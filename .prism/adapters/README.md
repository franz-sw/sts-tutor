# PRISM adapters in this repository

Upstream PRISM registers its gates for Claude Code, Cursor, Codex, Copilot
and Antigravity via `lib/prism-hook` + `lib/normalise.py`/`lib/emit.py`
(the five harnesses in `harnesses.json`). This project runs **OpenCode**,
which upstream does not support, so `prism.yml` carries no `harness:` key
and `./prism doctor` reports "no harness adapter selected" for the upstream
list.

The active adapter for this repository is the local OpenCode V2 plugin in
`.opencode/plugins/prism/index.ts`. It translates OpenCode events into the
canonical payloads the harness-agnostic gate scripts read
(`tool_input.file_path(s)`, `tool_input.command`, `stop_hook_active`) and
calls them directly:

| OpenCode event | Gate script | On failure |
|---|---|---|
| tool `execute.after` (edit/write/patch) | `.prism/verify/edit-gate.sh` | throws the finding back to the agent |
| tool `execute.before` (shell `git commit`/`git push`) | `.prism/verify/push-gate.sh` | throws, denying the command |
| `session.idle` | `.prism/verify/stop-gate.sh` | re-prompts the session with the findings (max 3) |
| permission `evaluate` (edit/write of a protected path) | — | escalates the decision to `ask` |

Manual use is always available and identical: `./prism run turn|commit|push|edit`.
