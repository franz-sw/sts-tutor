# Tasks

## 1. Navigation routes and shell selection

- [x] 1.1 Add `SettingsSetupRoute`, `SettingsPromptRoute`, and `SettingsStatsRoute` as `@Serializable data object`s under `AppRoute` in `shared/src/core/presentation/navigation/AppRoutes.kt`, plus an `isSettingsDestination(route: NavKey?)` helper covering the root and all sub-routes. Update `shared/src/App.kt` so the Settings `NavigationBar` item stays selected for every settings route while the bar remains visible. Extend `AppRoutesTest` to cover the helper and that `selectTopLevelRoute(backStack, SettingsRoute)` from a sub-route resets the stack to the root. Verify `.\kotlin.bat test` passes.

## 2. Settings screen split

- [x] 2.1 Extract the existing readiness banner, target/native language selectors, CEFR selector, provider/model selector, API key card, and related validation/status feedback into a `SettingsSetupScreen` composable, leaving current `SettingsScreen` behavior unchanged. Verify `.\kotlin.bat build` succeeds and the Settings tab still shows the same controls.
- [x] 2.2 Extract the additional system prompt editor into `SettingsPromptScreen` and the usage summary into `SettingsStatsScreen`, still hosted by the existing screen so behavior is unchanged. Verify `.\kotlin.bat build` succeeds.
- [x] 2.3 Replace the Settings root with a `SettingsRoot` list of `DefaultClickableItem` rows for Setup, Prompt, and Stats, register entries for all three sub-routes in `settingsEntries`, and push the matching route on click. Remove the old combined layout. Verify `.\kotlin.bat build` succeeds and manually confirm: root shows three rows, each opens its screen, system back returns to the root, the bottom bar stays visible with Settings selected, and tapping Settings from a sub-screen returns to the root.

## 3. Prompt history data layer

- [x] 3.1 Add the `@Serializable` `PromptHistoryEntry(id, text, savedAtEpochMs)` model in `settings/domain`, extend `SettingsLocalDataSource` and `SettingsRepository` with history flow/read/write/delete operations, and implement most-recently-saved-first ordering, exact-text deduplication, and deletion in `SettingsRepositoryImpl`. Update affected test fakes and add `SettingsRepositoryImplTest` coverage for ordering, deduplication, and deletion. Verify `.\kotlin.bat test` passes.
- [x] 3.2 Persist history in `AndroidSettingsLocalDataSource` as JSON under `additional_system_prompt_history` using the existing kotlinx.serialization setup, with missing or malformed data yielding an empty list. Add `AndroidSettingsLocalDataSourceTest` coverage that history survives reopening the DataStore and malformed JSON falls back to empty. Verify `.\kotlin.bat test` passes.

## 4. Prompt history presentation and UI

- [x] 4.1 Extend `DefaultClickableItem` with an optional trailing content slot for actions, preserving existing layout and defaults for current callers. Verify `.\kotlin.bat build` succeeds.
- [x] 4.2 Expose `promptHistory` in `SettingsUiState`, collect it in `SettingsViewModel`, and add `SelectPromptHistoryEntry` and `DeletePromptHistoryEntry` actions. Make Save record non-blank, non-default custom prompts after a successful save; Clear, Reset, and blank saves must not record. Selecting an entry must persist and display its text immediately; deleting must leave the active prompt and editor unchanged. Extend `SettingsViewModelTest` for all of these behaviors. Verify `.\kotlin.bat test` passes.
- [x] 4.3 Render the history on `SettingsPromptScreen` using `DefaultClickableItem` rows with two-line ellipsized text, a trailing delete action, and an empty-state message. Wire taps to apply and deletes to remove. Verify `.\kotlin.bat build` succeeds and manually confirm: saving a custom prompt adds it, re-saving moves it to the top without duplication, tapping applies it to the editor and next session, deleting removes it without changing the active prompt, and history survives restart.

## 5. Integration

- [x] 5.1 Run `.\kotlin.bat check` and `.\kotlin.bat test` from the repository root. Manually smoke-test the full Settings flow (Setup persistence, Prompt save/apply/delete, Stats usage), confirm the Live Tutor vocabulary opt-in from `live-tutor-session-controls` still works, and verify no Kotlin Toolchain, KMP boundary, or lint violations are reported.