# Design

## Context

`SettingsViewModel` manages drafts separately from saved settings, `AndroidSettingsLocalDataSource` reads preferences into `AppSettings`, and the `TutorSettingsPort` adapter in `AppModule` maps those settings to `TutorSessionSettings`. `TutorSessionController` takes a settings snapshot at startup and sends the result of `TutorPromptBuilder` as one `systemInstructions` string.

## Goals / Non-Goals

**Goals:** Reuse the existing preference and session-start paths while preserving the distinction between the default and an explicit opt-out.

**Non-Goals:** Editing the base prompt, changing tutor tools or provider protocols, and updating instructions mid-session.

## Decisions

- Add one `additionalSystemPrompt` preference with the English text defined once as an `AppSettings` default. A missing key resolves to that default; **Clear** writes an empty string so the default cannot reappear on restart. **Reset to default** removes the override so the built-in text is used again. No separate enabled flag is needed.
- Reuse the Settings draft pattern: **Save** commits the draft, and **Clear** and **Reset to default** commit immediately and refresh the editor. Preserve multiline text and normalize whitespace-only saves to an empty string. Draft edits alone do not change the next session's prompt.
- Carry the saved value through the existing `TutorSettingsPort` adapter. In `TutorPromptBuilder`, compose the full base prompt as today and add a blank line followed by the additional text only when it is non-blank. Keeping composition in the shared builder avoids provider-specific handling.

## Risks / Trade-offs

- Clearing could accidentally restore the default if it deletes the key → verify that Clear writes an empty string and that only Reset removes the override.
- Additional instructions influence model behavior but cannot guarantee a particular reply → verify the exact session instructions and use a live smoke check to see how the default behaves when a user opens with a topic.

## Migration Plan

Existing installs have no key for this preference and receive the English default on the first launch after upgrade. No data migration is needed.
