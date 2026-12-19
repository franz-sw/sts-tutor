# Design

## Context

`SettingsScreen` is currently one scrollable column containing readiness, session configuration, credentials, the additional prompt editor, and usage. `SettingsViewModel` observes `SettingsRepository.settingsState` plus an optional `UsageRepository`. Android persists scalar settings in a Preferences DataStore.

Navigation uses a sealed `AppRoute` with `LiveTutorRoute`, `VocabularyRoute`, and `SettingsRoute`; `navConfig` registers `subclassesOfSealed<AppRoute>()`, and `settingsEntries` currently registers only `SettingsRoute`. `App.kt` derives the selected tab from exact route equality.

The in-progress `live-tutor-session-controls` change adds `includeVocabularyInSession` to `AppSettings` and the settings repository. This design assumes that change lands first and deliberately keeps prompt history out of `AppSettings`.

## Goals / Non-Goals

**Goals:**
- Split Settings into a root list and focused Setup, Prompt, and Stats screens without changing session behavior.
- Persist custom additional prompts as an ordered history that can be applied or deleted.
- Preserve the existing draft/save contract for newly typed prompts while making history selection an immediate apply.
- Keep Settings selected and the bottom navigation visible on sub-screens.

**Non-Goals:**
- Vocabulary or session-count statistics; Stats starts with existing usage data only.
- Editing the generated base tutor prompt or changing how the additional prompt is appended.
- History size limits, search, export, cloud sync, or iOS implementation.
- Reworking the `includeVocabularyInSession` feature from the active change.

## Decisions

### 1. Flat settings sub-routes under `AppRoute`

Add `SettingsSetupRoute`, `SettingsPromptRoute`, and `SettingsStatsRoute` as `@Serializable data object`s implementing `AppRoute`, keeping `SettingsRoute` as the root list. `subclassesOfSealed<AppRoute>()` picks them up without serializer changes, and `settingsEntries` registers one entry per route.

Root rows call `backStack.add(...)`. The existing `NavDisplay(onBack = { backStack.removeLastOrNull() })` handles system back. Add an `isSettingsDestination(route: NavKey?)` helper in `AppRoutes.kt` so `App.kt` can mark Settings selected for the root and all three sub-routes. `selectTopLevelRoute` already clears the stack, so tapping Settings from a sub-screen returns to the root list.

**Alternative rejected:** turning `SettingsRoute` into a nested sealed hierarchy with a separate root object. It would rename an existing route, churn navigation tests and the Live Tutor callback, and add serialization uncertainty for no user-facing benefit.

### 2. Reuse the existing Settings ViewModel and state

Keep one `SettingsViewModel`, `SettingsUiState`, and `SettingsAction` hierarchy. Split the composables into `SettingsRoot`, `SettingsSetupScreen`, `SettingsPromptScreen`, and `SettingsStatsScreen`, each using the existing Koin entry pattern. Repository-backed state stays consistent regardless of whether Navigation 3 gives entries separate ViewModel instances; no behavior depends on sharing drafts between screens.

Move the existing cards rather than rewriting them: readiness/languages/CEFR/provider/API key to Setup, the additional prompt editor to Prompt, and `UsageSummaryCard` to Stats.

**Alternative rejected:** separate Setup/Prompt/Stats ViewModels. It would multiply state and test fakes while the active change is still touching the same settings code.

### 3. Persist history separately from scalar settings

Add a `@Serializable` `PromptHistoryEntry(id: String, text: String, savedAtEpochMs: Long)` in `settings/domain`. Expose it through `SettingsRepository`/`SettingsLocalDataSource` as a `Flow<List<PromptHistoryEntry>>` plus write/delete operations. The repository owns ordering and deduplication; the data source owns serialization.

On Android, store the list as JSON under a new `additional_system_prompt_history` string preference using the existing `kotlinx.serialization` dependency. Decode failures or a missing key produce an empty list.

**Alternatives rejected:** adding history to `AppSettings` would change the scalar settings contract and collide with the active change's data-model delta; Room or a new file format is unnecessary for a small settings-owned list.

### 4. History operations and ordering

- `SaveAdditionalSystemPrompt`: after the existing save succeeds, record the exact saved text when it is non-blank and not equal to `AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT`. `Clear`, `Reset`, blank saves, and saving the built-in default do not add entries.
- Deduplicate by exact text. Re-saving an existing entry moves it to the front and refreshes its timestamp instead of duplicating it.
- `SelectPromptHistoryEntry(id)`: look up the entry, persist its text through `updateAdditionalSystemPrompt`, and update both the active prompt and editor draft immediately. Applying does not reorder history.
- `DeletePromptHistoryEntry(id)`: remove only the history entry. The active prompt and editor are untouched, even if the deleted entry supplied the active text.
- History is most-recently-saved first and uncapped in this change.

### 5. UI composition

The root uses `DefaultClickableItem` rows for Setup, Prompt, and Stats. Extend `DefaultClickableItem` with an optional trailing content slot so history rows can expose a delete `IconButton`; existing callers keep the current layout.

The Prompt screen remains a `verticalScroll` column. Render history as a regular `Column`, not a nested `LazyColumn`, with two-line ellipsized prompt text and an empty-state message. Setup and Stats reuse the existing cards and feedback components.

### 6. Verification strategy

- Common ViewModel tests: history observation, save filtering, deduplication/order, apply updates active prompt and draft, delete preserves active prompt.
- Repository tests: history writes, ordering, and deletion through a fake local data source.
- Android DataStore tests: history survives reopening and malformed JSON yields an empty list.
- Navigation tests: `isSettingsDestination` recognizes all settings routes, and selecting Settings from a sub-route resets the stack to `SettingsRoute`.

## Risks / Trade-offs

- **Overlap with `live-tutor-session-controls`** → Apply this change after it and keep history out of `AppSettings`; expect to merge only test fakes and repository interfaces.
- **Corrupt or legacy history JSON** → Treat decode failures as empty history; the extra preference is ignored by older app versions.
- **Read-modify-write history updates** → Settings actions are user-initiated and sequential; keep writes in the repository and move to an atomic DataStore transform if concurrent writers appear.
- **Unbounded history growth** → Accept for now because entries are small and user-created; add a cap only if real usage warrants it.
- **Long prompt text in rows** → Limit history rows to two lines with ellipsis; the full text remains in the editor after applying.

## Migration Plan

No migration is required. Existing installs have no history key and start with an empty list. Rollback is safe: older versions ignore the additional preference and continue using the separately stored active prompt.

## Open Questions

None.