---
name: minor-change-plan
description: Write a short, temporary implementation plan for a minor fix or small, localized change. Use when asked to plan a minor change or to plan and implement it.
---

# Minor Change Plan

1. Read the relevant project instructions and inspect the affected code. Use this skill for a well-scoped change with a clear outcome. Follow the project's OpenSpec workflow for non-trivial changes. Ask a focused question if uncertainty about the scope or expected behavior would change the plan.
2. Before editing code, save a Markdown plan outside the repository. Prefer the approved OpenCode temp directory (on Windows, `$env:LOCALAPPDATA/Temp/opencode` when available); otherwise use the OS temp directory. Use a `ststutor-plans` subdirectory and a unique filename such as `<change-slug>-<unique-id>.md`. Save the exact path for cleanup and share it with the user so the plan can be resumed later.
3. Keep the plan short. State the desired outcome, list 2–4 concrete implementation steps with likely file paths, and name the smallest relevant verification check. End every plan with: **Cleanup: Delete this plan file after implementation and verification are complete.**
4. If asked only to plan, stop after saving the file and reporting its path. If implementation is requested, use the saved plan and run the relevant checks. After successful implementation and verification, delete only that exact plan file, confirm it is gone, and report its removal. If implementation or verification is blocked, keep the file for resumption and report its path.
