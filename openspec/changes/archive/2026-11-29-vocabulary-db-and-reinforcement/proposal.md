# Proposal

## Why

STSTutor's core pedagogical loop relies on capturing unknown words encountered during voice tutoring, actively targeting each word 3 times in subsequent conversations, and then transitioning mastered words to spaced maintenance. Currently, the `vocabulary/` feature slice is only a placeholder screen with no local database, reinforcement engine, or vocabulary management UI. Adding local Room-backed SQLite persistence, the reinforcement engine, and the Vocabulary screen establishes the data and UI foundation before live tutor tool-call integration.

## What Changes

- Integrate Room3 KMP (`androidx.room3:room3-runtime`, `androidx.room3:room3-compiler` via KSP2, and `androidx.sqlite:sqlite-bundled`) into `shared/` and `libs.versions.toml` with per-platform schema export paths for Kotlin Toolchain (Amper) without Gradle.
- Define domain models (`VocabularyItem`, `VocabularyStatus`, `VocabularyPracticeLog`, `SessionVocabulary`) and `VocabularyRepository` in `shared/src/vocabulary/domain/`.
- Implement `VocabularyReinforcementEngine` in `shared/src/vocabulary/domain/` encapsulating:
  - Case-insensitive deduplication per target language when adding unknown words.
  - Timestamped `VocabularyPracticeLog` recording and `practiceCount` increments.
  - Active-targeting threshold (`practiceCount < 3` stays in `ACTIVE_TARGETING`; reaching `3` transitions to `MAINTENANCE` with a 3-day initial cooldown).
  - Progressive maintenance cooldown scheduling (`3d -> 7d -> 14d -> 30d` cap) on subsequent maintenance practices.
- Implement Room entities, DAOs, database, and `VocabularyRepositoryImpl` in `shared/src/vocabulary/data/` with Android database builder wiring in `shared/src@android/vocabulary/`, including `getWordsForSession(targetLanguage, now, activeLimit, maintenanceDueLimit)`.
- Wire `vocabularyModule` (common) and `androidVocabularyModule` (Android) into Koin (`AppModule.kt` and `MainActivity.kt`).
- Replace `VocabularyPlaceholderScreen` with a full MVI Vocabulary screen (`VocabularyViewModel`, `VocabularyUiState`, `VocabularyAction`, `VocabularyScreen`) displaying Active vs. Maintenance filterable/grouped word lists, `X/3` practice progress, last practiced timestamp, next due date, and delete/reset actions.
- Add unit tests covering the 3-hit threshold, timestamp logging, case-insensitive deduplication, cooldown progression, session query filtering, and ViewModel state transitions.

## Capabilities

### New Capabilities
- `vocabulary-persistence`: Local SQLite persistence via Room3 KMP for `VocabularyItem` and `VocabularyPracticeLog`, case-insensitive per-language deduplication, session-ready querying, and delete/reset operations.
- `vocabulary-reinforcement`: Domain reinforcement engine (`VocabularyReinforcementEngine`) managing the 3-hit active-targeting lifecycle, timestamped practice logging, transition to maintenance, and progressive cooldown intervals (`3d -> 7d -> 14d -> 30d`).
- `vocabulary-management-ui`: Compose Multiplatform Vocabulary screen with Active/Maintenance filtering, practice progress (`X/3`), timestamps/due dates, and word reset/delete actions.

### Modified Capabilities
- `app-navigation-shell`: Update `VocabularyRoute` from a placeholder screen to the functional Vocabulary management screen.

## Impact

- **Dependencies (`libs.versions.toml`, `shared/module.yaml`)**: Adds `androidx.room3:room3-runtime`, `androidx.room3:room3-compiler` (KSP2), and `androidx.sqlite:sqlite-bundled`, plus per-platform `room.schemaLocation` KSP options.
- **Codebase**:
  - `shared/src/vocabulary/{domain,data,presentation,di}/`
  - `shared/src@android/vocabulary/{data,di}/`
  - `shared/src/core/di/AppModule.kt`
  - `androidApp/src/MainActivity.kt`
  - `shared/test/vocabulary/`
- **Non-goals**: Live Tutor WebSocket tool-call wiring (handled in a separate Live Tutor integration change) and iOS database builder implementation (`src@ios/` remains stubbed).
