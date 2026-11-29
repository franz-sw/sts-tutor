# Design

## Context

`STSTutor` uses JetBrains Kotlin Toolchain (Amper) with `shared/` (`kmp/lib` targeting `android`, `iosArm64`, `iosSimulatorArm64`) and `androidApp/` (`android/app`). Per `AGENTS.md`, Gradle files are forbidden, features live under `shared/src/<feature>/{domain,data,presentation,di}/`, features never import each other directly, and Koin uses Kotlin DSL `module { … }` without annotations.

Currently, `shared/src/vocabulary/` contains only `presentation/VocabularyScreen.kt` with a placeholder composable. `kotlinx-datetime` (`0.7.1`), `kotlinx-coroutines-core` (`1.11.0`), and `koin` (`4.2.2`) are already configured in `libs.versions.toml`.

## Goals / Non-Goals

**Goals:**
- Integrate Room3 KMP with Kotlin Toolchain's built-in KSP2 support and `BundledSQLiteDriver`.
- Keep all reinforcement rules (`VocabularyReinforcementEngine`) pure, deterministic, and testable in common `shared/test/` without Android runtime dependencies.
- Enforce case-insensitive per-language deduplication at both the domain/repository and SQLite index levels.
- Provide `getWordsForSession(targetLanguage, now, activeLimit, maintenanceDueLimit)` ready for future Live Tutor session initialization.
- Replace the Vocabulary placeholder with an MVI Compose Multiplatform screen matching the existing `settings/` architecture and `core/presentation/design_system/` components.

**Non-Goals:**
- Wiring Live Tutor WebSocket tool calls (`save_unknown_word`, `record_vocabulary_practice`) — deferred to the Live Tutor integration change.
- Implementing an iOS `RoomDatabase.Builder` in `src@ios/` (kept stubbed per `AGENTS.md`).

## Decisions

### 1. Room3 KMP + `BundledSQLiteDriver` via Kotlin Toolchain KSP2
- **Choice**: Use `androidx.room3:room3-runtime:3.0.3`, `androidx.room3:room3-compiler:3.0.3` (KSP2 processor), and `androidx.sqlite:sqlite-bundled:2.7.1` in `libs.versions.toml` and `shared/module.yaml`.
- **Schema Export**: Configure per-platform `room.schemaLocation` (`./schemas@android`, `./schemas@iosArm64`, `./schemas@iosSimulatorArm64`) under `settings@<platform>.kotlin.ksp.processorOptions` in `shared/module.yaml` to prevent concurrent KSP invocations from corrupting schema JSON files.
- **Database Construction**: Define `@Database(entities = [VocabularyItemEntity::class, VocabularyPracticeLogEntity::class], version = 1)` and `@ConstructedBy(VocabularyDatabaseConstructor::class)` in `shared/src/vocabulary/data/`. Provide the platform `RoomDatabase.Builder<VocabularyDatabase>` in `shared/src@android/vocabulary/data/AndroidVocabularyDatabase.kt` using `BundledSQLiteDriver()` and `Dispatchers.IO`.
- **Alternative Considered**: SQLDelight — rejected because Room3 KMP has first-party Kotlin Toolchain KSP2 support and was explicitly preferred.

### 2. Pure Domain `VocabularyReinforcementEngine`
- **Choice**: Implement `VocabularyReinforcementEngine` as a pure Kotlin class in `shared/src/vocabulary/domain/` with explicit `now: Instant` parameters (defaulting via an injectable `Clock` or `Instant.fromEpochMilliseconds` in callers).
- **Rules**:
  - `ACTIVE_TARGETING_TARGET_COUNT = 3`.
  - Progression intervals: `listOf(3, 7, 14, 30)` days.
  - Adding an unknown word:
    - Trims `term` and computes `normalizedTerm = term.trim().lowercase()`.
    - If absent for `targetLanguage`: creates `VocabularyItem` with `status = ACTIVE_TARGETING`, `practiceCount = 0`, `maintenanceIntervalDays = 0`, `createdAt = now`, `lastPracticedAt = null`, `nextDueAt = now`.
    - If present in `ACTIVE_TARGETING`: preserves `practiceCount` and `status`, updates `explanation` if the new explanation is non-blank.
    - If present in `MAINTENANCE`: reactivates to `ACTIVE_TARGETING` with `practiceCount = 0`, `maintenanceIntervalDays = 0`, `nextDueAt = now`, and updates `explanation` if non-blank.
  - Recording practice (`recordPractice(item, now, contextNote)`):
    - Creates a `VocabularyPracticeLog` with `practicedAt = now` and `contextNote`.
    - Increments `practiceCount` and sets `lastPracticedAt = now`.
    - If `status == ACTIVE_TARGETING` and new `practiceCount < 3`: stays `ACTIVE_TARGETING`, `nextDueAt = now`.
    - If `status == ACTIVE_TARGETING` and new `practiceCount >= 3`: transitions to `MAINTENANCE`, `maintenanceIntervalDays = 3`, `nextDueAt = now + 3.days`.
    - If `status == MAINTENANCE`: advances `maintenanceIntervalDays` to the next step in `[3, 7, 14, 30]` (capped at `30`), and sets `nextDueAt = now + maintenanceIntervalDays.days`.
- **Rationale**: Keeping state transitions in a pure domain engine allows exhaustive, fast unit tests in `shared/test/` without needing an Android emulator or SQLite driver.

### 3. SQLite Schema & Case-Insensitive Deduplication
- **`vocabulary_items` table**:
  - `id: String` (PrimaryKey, UUID/random string generated in domain/data)
  - `term: String`
  - `normalizedTerm: String` (trimmed + lowercase)
  - `targetLanguage: String`
  - `userLanguage: String`
  - `explanation: String`
  - `status: String` (`"ACTIVE_TARGETING"` | `"MAINTENANCE"`)
  - `practiceCount: Int`
  - `maintenanceIntervalDays: Int`
  - `createdAtEpochMs: Long`
  - `lastPracticedAtEpochMs: Long?`
  - `nextDueAtEpochMs: Long`
  - Unique index on `(normalizedTerm, targetLanguage)` and index on `(targetLanguage, status, nextDueAtEpochMs)`.
- **`vocabulary_practice_logs` table**:
  - `id: String` (PrimaryKey)
  - `vocabularyItemId: String` (ForeignKey referencing `vocabulary_items(id)` with `onDelete = CASCADE`)
  - `practicedAtEpochMs: Long`
  - `contextNote: String?`
  - Index on `(vocabularyItemId, practicedAtEpochMs)`.

### 4. Cross-Feature Target Language Decoupling
- **Choice**: Define a minimal `TargetLanguageProvider` interface (`val targetLanguage: Flow<String>`) in `shared/src/vocabulary/domain/`. Bind its implementation in `shared/src/core/di/AppModule.kt` by adapting `SettingsRepository.settingsState` (`map { it.settings.targetLanguage }.distinctUntilChanged()`).
- **Rationale**: Preserves the `AGENTS.md` rule that `vocabulary/` never imports `settings/` while allowing `VocabularyViewModel` to automatically display words for the user's currently configured target language.

### 5. MVI Presentation & Koin Wiring
- Follow the `SettingsViewModel` / `SettingsScreen` pattern:
  - `VocabularyUiState` (filter: `ALL` | `ACTIVE_TARGETING` | `MAINTENANCE`, `targetLanguage`, `items`, counts, `itemPendingDelete`, `isLoading`).
  - `VocabularyAction` (`SelectFilter`, `ResetItem`, `RequestDeleteItem`, `ConfirmDeleteItem`, `DismissDeleteDialog`).
  - `VocabularyRoot` + stateless `VocabularyScreen` using `CustomElevatedCard`, `FilterChip`, `LCHeadline`, `HintCard`, and `AlertDialog`.
  - `vocabularyEntries` in `VocabularyScreen.kt` updated to render `VocabularyRoot()`.

## Risks / Trade-offs

- **Room3 KSP2 in Kotlin Toolchain multiplatform tests**: Running JVM unit tests in `shared/test/` does not require Android's SQLite if repository/engine tests use an in-memory fake DAO or pure `VocabularyReinforcementEngine` tests. → Mitigation: Keep `VocabularyReinforcementEngine` pure Kotlin and test `VocabularyRepositoryImpl` against a `FakeVocabularyDao` in `shared/test/`, while verifying compilation and Room KSP codegen via `.\kotlin.bat build` and `.\kotlin.bat check`.
- **iOS target KSP compilation**: `shared/module.yaml` declares `iosArm64` and `iosSimulatorArm64`. → Mitigation: Configure `room.schemaLocation` per platform and keep `VocabularyDatabaseConstructor` annotated with `@Suppress("NO_ACTUAL_FOR_EXPECT")` or standard Room3 `RoomDatabaseConstructor<VocabularyDatabase>` pattern so all declared platforms compile cleanly.
