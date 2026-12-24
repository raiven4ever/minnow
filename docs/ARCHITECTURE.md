# Minnow architecture

Minnow is a local Android app. The Gradle project has two modules, `:app` and the `:audit` lint checks. [App configuration](../app/build.gradle) sets Java 17 source compatibility, API 24 minimum and API 37 target. See the [source map and build guide](../README.md#source-map) for package boundaries, JDK requirements and verification.

## Trace a session

1. [MainActivity](../app/src/main/kotlin/io/github/raiven4ever/minnow/MainActivity.kt) receives shares, owns separate training and Library file pickers and forwards lifecycle events. [MinnowScreen](../app/src/main/kotlin/io/github/raiven4ever/minnow/ui/MinnowScreen.kt) renders the published Java state. `TrainingController.Navigation` manages entry points and Back destinations.
2. [TrainingController](../app/src/main/java/io/github/raiven4ever/minnow/android/TrainingController.java) owns screen state on the main thread. Home import and Android shares use `PgnInput`, identify the player, check the training identity and run `Exercises.analyze` with Stockfish. The database records the Library item, game and all analyzed moves together. Schema 6 keeps the original classification in `sourceGrade` separate from the live attempt grade. `GameSettings` persists the Survival filter. `LibraryTraining.filter()` applies it to counts and selection, keeping standalone boards eligible. Older game exercises migrate as blunders. Opening that game and side from the Library fills in missing moves once, preserving existing attempts by game and ply. Library import saves material independently of training.
3. [Store](../app/src/main/java/io/github/raiven4ever/minnow/android/Store.java) resumes the first unfinished exercise from Home. `LibraryTraining` also supports selecting an item and game side, or starting directly from a saved FEN. Completion uses the same filtered count as Home. Next position prioritizes the selected game and side, then continues the Home queue. Only opening a saved FEN explicitly can start a fresh attempt at a completed position. `GameBoard` handles selection, legal targets and promotion. `TrainingController.Game` coordinates grading and replies. `Survival` owns the rules for the player, opponent, review and complete phases.
4. [TrainingJobs](../app/src/main/java/io/github/raiven4ever/minnow/android/TrainingJobs.java) serializes database and Stockfish work, runs prediction separately and delivers current results through the main handler. Page changes invalidate old callbacks. Backgrounding stops active analysis. Restoring pending input checks the exercise and played line.

## Saved material and study

- [LibraryController](../app/src/main/java/io/github/raiven4ever/minnow/android/LibraryController.java) publishes Library snapshots and delegates writes to `Library`. Use `PgnInput.checked` for the 512 KiB UTF-8 text limit, including merged games. Saving a game or position needs no player selection, engine search or Recall enrollment.
- SQLite v4 keeps the original player, games and exercises. [LibraryRows](../app/src/main/java/io/github/raiven4ever/minnow/android/LibraryRows.java) links each v1 game to a new item on upgrade. The item ID ties together original sources, collection memberships and attempts. Copy and cut change memberships. Deleting hides the item and attempts. Purging after 30 days on access removes dependent rows through a database trigger.
- `LibraryEntry` builds a matching key from the first five normalized FEN fields and, for games, the variant and mainline moves. Keep the full six-field FEN and original text. Reuse preserves sources and merges notes by ply through `PgnNotes`. Keep both creates another ID. Training import uses a separate player-specific `Pgn.key`.
- [StudyController](../app/src/main/java/io/github/raiven4ever/minnow/android/StudyController.java) coordinates board input and a temporary `AnalysisSession` with its own cursor and variation. `StudySearch` uses a separate job generation on the shared worker. Navigation cancels stale replies. The session leaves the saved game and Survival grade untouched. Entering from a blunder applies the attempted move to a copy and retains the review for Back.

## Play and Recall

- `Practice.Routes` loads saved items, shortcuts, bot estimates and paused state on the shared worker. `StudyOptions` keeps the analyst and both player roles separate unless explicitly linked. `BoardDraft` permits incomplete boards until a launch or save validates them. A replacement and its collection memberships are written in one transaction.
- `PlayStore` introduced v3 ratings, a single resumable match and Recall tables. Version 4 keys opening shortcuts by game, ply and the variation’s UCI move sequence. `OpeningLines` walks nested PGN alternatives. Saved games supply opening material. An ordinary favorite opens the library item.
- Home reads the paused match title from `match_state` first. After a successful finish, `PlayStore` saves one setup snapshot in `GameSettings` independently of Library autosave. `Practice.Routes.replay` reloads ratings and rechecks for a paused game. `PlaySetup.LastPlayed` reuses the skill and starting board, rerolls Fischer Random and matches a compatible opponent. `Bookmarks` controls visibility independently of pins and favorites.
- `Match` holds pregame rating, fixed bot settings, start FEN and subsequent moves. A committed result consumes the paused slot and updates only the rated skill in the same transaction. `FischerRandom` uses Shredder-FEN rook files and king-to-rook UCI castling. Only Stockfish participates in Fischer Random matchmaking.
- `Enrollment` checks identity before starting Patricia. `DeckStore` saves a complete answer and its source links, independently of the library item lifetime. `Recall` restores answers and uses monotonic foreground time.
- `RecallOptions` holds the global deck settings. `RecallQueue` uses the same local study day and grade history for Home and Recall. By default up to 20 new puzzles share the daily allowance of 200 with due reviews. Same-day steps continue after the limit. Undo removes the latest grade, returning its allowance and reversing any automatic suspension.
- `Schedule` uses [Anki's learning steps](https://github.com/ankitects/anki/blob/26.11/rslib/src/scheduler/states/steps.rs) with 1m and 10m for learning and 10m for relearning. `Fsrs` implements the [FSRS-6 equations](https://github.com/open-spaced-repetition/fsrs-rs/blob/v6.6.2/src/model.rs) and [21 default weights](https://github.com/open-spaced-repetition/fsrs-rs/blob/v6.6.2/src/inference.rs) at 90% retention. `StudyDay` uses local calendar dates with Java time desugaring for API 24 and 25.
- Schema 5 adds settings and learning progress to the existing grade history. `RecallStorage` replays prior grades to rebuild memory while retaining due dates. Only an explicit rescheduling preference changes existing review dates on a model change. `RecallLab` runs local prediction scoring, bounded coordinate search and a 30-day forecast. These tools and easy-day weighting are Minnow implementations and can give different results from Anki.

## Extension boundaries

Reuse the [Java packages](../app/src/main/java/io/github/raiven4ever/minnow) under `io.github.raiven4ever.minnow`. Each layer can depend on the preceding portable layers.

| Package | Reuse and constraints |
| --- | --- |
| `chess` | Use `Chess` and its FEN, notation, adjudication and move helpers for board semantics. Use `Pgn` for game parsing. Verify format and variant support against the requested cases. |
| `engine` | Reuse `Evaluation`, `Stockfish` and `Maia`. `Analysis` serves Survival prediction and grading. Study displays a White-relative score and short principal variation from `Stockfish.Search.summary`. |
| `training` | Extend exercise extraction and session transitions here. Keep these three packages independent of Android, app resources and UI. |
| `android` | Keep lifecycle coordination, files, jobs, engine setup and SQLite here. `Engines` manages the native Stockfish process and Maia ONNX model. Check [engine packaging](engines.md) for device and emulator differences. |

Keep production logic and tests in Java by default. Kotlin files must use Compose directly. Keep navigation, rendering, animations and transient presentation state in [the UI](../app/src/main/kotlin/io/github/raiven4ever/minnow/ui). Java never imports Kotlin application code or Compose. Follow [EditorConfig](../.editorconfig) and match [JVM tests](../app/src/test/java/io/github/raiven4ever/minnow) to their source packages.

## Portable rules ready for callers

Keep these Java helpers independent of controller lifetimes.

- [PositionEditor.switchTurn](../app/src/main/java/io/github/raiven4ever/minnow/chess/PositionEditor.java) checks the current king, creates a fresh root and clears en passant. `AnalysisSession` retains the previous line and `StudyBoard` retains the viewing orientation.
- [Rating](../app/src/main/java/io/github/raiven4ever/minnow/training/Rating.java) holds one skill's points and game count. Callers filter eligible calibrated bot IDs before selecting the nearest estimate and apply a finalized result exactly once.
- [ReducedMaterial](../app/src/main/java/io/github/raiven4ever/minnow/training/ReducedMaterial.java) builds 15 ordinary chess starts. Supply independent ratings and a random source for weakest-set selection, then match with the selected rating.
- [RecallAnswers.freeze](../app/src/main/java/io/github/raiven4ever/minnow/training/RecallAnswers.java) checks complete, equal-depth, mover-relative scores using `Evaluation.Score`. Only explicit card creation runs Patricia. Save the top move and accepted set together before enrollment. Reviews restore that snapshot without engine access. Missing or invalid answers cannot change the schedule.

## Review shared changes

- Give shared controller state, job cancellation and navigation contracts one owner. Specify events, errors, retry behavior, back destinations and restoration before parallel UI and backend edits.
- Test fresh creation and migration against existing progress before changing storage. For isolated in-memory checks install the matching debug and Android test APKs on a disposable device. Run `adb shell am instrument -w -e library true io.github.raiven4ever.minnow.test/io.github.raiven4ever.minnow.android.AnalysisBenchmark` there. The flag selects [LibraryCheck](../app/src/androidTest/java/io/github/raiven4ever/minnow/android/LibraryCheck.java) instead of the engine benchmark.
- Check each requested behavior against the current code. The local `docs/user-stories.md` defines product intent. Update this map when integration changes a shared boundary or adds a reusable system.
