# Tasks

## 1. Settings and persistence

- [x] 1.1 Add the specified English default to `AppSettings` and wire save and reset through the settings repository and Android DataStore. Verify that a missing key uses the default, multiline text and an explicit empty value survive restart, and reset restores the default.
- [x] 1.2 Add the multiline editor and Save, Reset to default, and Clear actions to Settings. Verify with Settings view-model tests that drafts are saved only on Save, clearing and resetting update the displayed and saved values, and an empty prompt does not affect readiness.

## 2. Session prompt

- [x] 2.1 Pass the saved value through `TutorSettingsPort` and append it in `TutorPromptBuilder`. Verify in prompt and session tests that default or custom text follows the complete base prompt, blank input produces the exact base prompt, and saved changes take effect on the next session.

## 3. Integration verification

- [x] 3.1 Run `./kotlin.bat test` and `./kotlin.bat check` on Windows. With an Android device or emulator and a configured provider, start a live session with the default and open with a specific topic; check that the tutor responds directly. Clear the prompt and confirm after a restart that the field is still empty and a new session can start.
