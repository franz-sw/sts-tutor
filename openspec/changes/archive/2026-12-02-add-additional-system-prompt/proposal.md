# Proposal

## Why

Users need a way to personalize how the tutor responds while retaining the app's generated tutoring instructions. By default, the tutor should get straight to the topic when the user opens with one.

## What Changes

- Add an optional, multiline **Additional System Prompt** in Settings with **Save**, **Reset to default**, and **Clear** actions.
- Use a built-in English instruction when no preference has been saved. Persist custom text or an explicit empty value across restarts.
- Append the saved non-blank text immediately below the generated base prompt when a new live session starts. Empty or whitespace-only values add nothing.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `tutor-settings`: Define the optional setting, its default text, and edit, reset, clear, and persistence behavior.
- `ai-tutor-prompt-and-tools`: Define where and when the additional instructions are included in the session prompt.

## Impact

Settings UI and Android preferences, the app's settings-to-session adapter, and the provider-independent prompt builder.
