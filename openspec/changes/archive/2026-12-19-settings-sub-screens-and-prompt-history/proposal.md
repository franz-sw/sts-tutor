# Proposal

## Why

Settings has grown into one long scrolling page that mixes session setup, prompt editing, and usage statistics. Splitting it into focused sub-screens makes each task easier to find and gives custom prompts a reusable history, so users do not have to retype or lose previously saved instructions.

## What Changes

- Replace the Settings root screen with a list built from `DefaultClickableItem`: **Setup**, **Prompt**, and **Stats**.
- Add dedicated sub-screens:
  - **Setup**: session readiness, target/native language, CEFR level, provider/model, and API key.
  - **Prompt**: additional system prompt editor plus a history of previously saved custom prompts.
  - **Stats**: the existing per-model usage summary (Today, This month, Total).
- Persist custom additional prompts in a history list. Saving a non-blank, non-default prompt adds or refreshes its history entry. Tapping a history entry immediately makes it the active prompt and loads it into the editor. Each entry can be deleted without changing the active prompt.
- Keep the bottom navigation bar visible on settings sub-screens, keep Settings selected, and return to the settings root list when the Settings tab is tapped from a sub-screen. System back pops to the settings list.
- No new external dependencies.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `tutor-settings`: Replace the single-page Settings requirement with a root list and Setup/Prompt/Stats sub-screens; move the Usage section into Stats; extend the additional system prompt requirement with persisted history, apply-on-tap, and deletion.
- `app-navigation-shell`: Add settings sub-routes under the existing `AppRoute` hierarchy, define back-stack behavior for sub-screens, and keep the Settings top-level destination selected while any settings sub-screen is shown.

## Impact

- `shared/src/core/presentation/navigation/AppRoutes.kt`: new settings sub-routes.
- `shared/src/App.kt`: top-level selected-state handling for settings sub-routes.
- `shared/src/settings/presentation/`: split the current screen into root/setup/prompt/stats composables and extend state, actions, and the ViewModel for history.
- `shared/src/settings/domain/` and `shared/src/settings/data/`: a serializable history entry model plus repository/data-source methods that expose history separately from scalar `AppSettings`.
- `shared/src@android/settings/data/AndroidSettingsLocalDataSource.kt`: JSON-backed history persistence in the existing DataStore.
- Tests under `shared/test/settings/`, `shared/test@android/settings/`, and `shared/test/core/presentation/navigation/`.
- Sequencing note: the in-progress `live-tutor-session-controls` change also edits `AppSettings`, `SettingsRepository`, and settings tests. This change should be applied after it, or the overlapping edits must be merged deliberately.