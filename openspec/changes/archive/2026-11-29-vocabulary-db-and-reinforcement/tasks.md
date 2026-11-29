# Tasks

## 1. Room3 KMP & Kotlin Toolchain Configuration

- [x] 1.1 Add `room3 = "3.0.3"` and `sqlite = "2.7.1"` versions plus `androidx-room3-runtime`, `androidx-room3-compiler`, and `androidx-sqlite-bundled` libraries to `libs.versions.toml`, and configure `shared/module.yaml` with runtime dependencies, KSP2 processor, and per-platform `room.schemaLocation` (`./schemas@android`, `./schemas@iosArm64`, `./schemas@iosSimulatorArm64`); verify with `.\kotlin.bat check`.

## 2. Domain Models, Reinforcement Engine & Repository Contract

- [x] 2.1 Create `VocabularyStatus`, `VocabularyItem`, `VocabularyPracticeLog`, `SessionVocabulary`, `TargetLanguageProvider`, and `VocabularyRepository` in `shared/src/vocabulary/domain/`; verify compilation via `.\kotlin.bat build`.
- [x] 2.2 Implement `VocabularyReinforcementEngine` in `shared/src/vocabulary/domain/` covering new-word initialization (`ACTIVE_TARGETING`, `practiceCount = 0`, `nextDueAt = now`), case-insensitive per-language deduplication/reactivation, timestamped practice log creation, 3-hit transition to `MAINTENANCE` with 3-day cooldown, and progressive maintenance intervals (`3 -> 7 -> 14 -> 30` days).
- [x] 2.3 Add `VocabularyReinforcementEngineTest` in `shared/test/vocabulary/domain/` verifying the 3-hit threshold, timestamped log creation, case-insensitive deduplication, reactivation from maintenance, and progressive cooldown scheduling; verify with `.\kotlin.bat test`.

## 3. Room3 Persistence Layer & Android Wiring

- [x] 3.1 Create `VocabularyItemEntity`, `VocabularyPracticeLogEntity`, entity-to-domain mappers, `VocabularyDao`, and `VocabularyDatabase` (`@ConstructedBy(VocabularyDatabaseConstructor::class)`) in `shared/src/vocabulary/data/` with unique index on `(normalizedTerm, targetLanguage)` and cascade delete on practice logs; verify KSP codegen and schema export with `.\kotlin.bat build`.
- [x] 3.2 Implement `VocabularyRepositoryImpl` in `shared/src/vocabulary/data/` integrating `VocabularyDao` and `VocabularyReinforcementEngine`, including `getWordsForSession(targetLanguage, now, activeLimit, maintenanceDueLimit)`, `addUnknownWord`, `recordPractice`, `resetWord`, and `deleteWord`.
- [x] 3.3 Add `VocabularyRepositoryImplTest` in `shared/test/vocabulary/data/` using a fake DAO to verify deduplication, `getWordsForSession` filtering/limits, practice logging, reset, and delete behavior; verify with `.\kotlin.bat test`.
- [x] 3.4 Implement `AndroidVocabularyDatabase.kt` (using `BundledSQLiteDriver`) and `androidVocabularyModule` in `shared/src@android/vocabulary/`, create `vocabularyModule` in `shared/src/vocabulary/di/VocabularyModule.kt`, and wire `vocabularyModule`, `TargetLanguageProvider` adapter, and `androidVocabularyModule` in `AppModule.kt` and `MainActivity.kt`; verify with `.\kotlin.bat build`.

## 4. Vocabulary Management UI (Compose Multiplatform)

- [x] 4.1 Create `VocabularyUiState`, `VocabularyFilter`, `VocabularyAction`, and `VocabularyViewModel` in `shared/src/vocabulary/presentation/` observing `TargetLanguageProvider` and `VocabularyRepository` and handling filter, reset, and delete-confirmation actions.
- [x] 4.2 Add `VocabularyViewModelTest` in `shared/test/vocabulary/presentation/` verifying initial load, Active vs. Maintenance filtering, reset action, and delete confirmation flow; verify with `.\kotlin.bat test`.
- [x] 4.3 Implement `VocabularyRoot` and `VocabularyScreen` in `shared/src/vocabulary/presentation/VocabularyScreen.kt` (replacing `VocabularyPlaceholderScreen`) showing Active vs. Maintenance filter chips, `X/3` practice progress, last practiced timestamp, next due date, reset/delete actions, and delete confirmation dialog; update `vocabularyEntries` to render `VocabularyRoot()`.

## 5. End-to-End Verification

- [x] 5.1 Run `.\kotlin.bat check` and `.\kotlin.bat test` across the workspace to confirm all KSP-generated Room code, Android compilation, and unit tests pass cleanly.
