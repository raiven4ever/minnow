# Minnow

Practice positions from your own chess games on Android. Share a PGN or choose a file, select your username and start Survival. Stockfish 19 classifies your moves during import and grades training moves at depth 16 by default. While you think, Maia 3 predicts likely moves so Stockfish can check them in advance. Maia plays the opponent at 2000. Everything runs locally.

In **Home → Settings → Survival analysis**, select Time (milliseconds), Depth or Nodes. Edit any of the three values and tap Save. Minnow remembers all three and applies the selected limit to each Stockfish search. While you think, it works through the remaining legal moves in Maia’s predicted order. Only Time mode imposes a time limit. High depth and node settings can increase grading time and battery use. PGN import keeps its own 40,000-node limit.

The working tree also includes a Library for PGNs and FENs, standalone Analysis, bot games and Recall. Use Play for Standard, Fischer Random, saved opening lines, custom setups and reduced material. Only Add to Recall creates puzzles. Patricia saves answers at creation so review works without an engine search. Completed bot games appear in Library → Games by default. Choose Settings → Manual to save individual games instead. Use Export .pgn to write a file or Share PGN to send the moves as text.

**Last played** on Home opens setup for your most recent finished bot game, even with manual saving. It remembers the starting position, side and rated choice. Fischer Random draws a new board. Standard uses the existing Play Standard button. A paused game takes priority until you finish it. To hide the shortcut, turn off **Edit shortcuts → Show last played mode** and tap **Save shortcuts**.

**Home → Settings → Survival moves** lets you choose any combination of Best, Excellent, Good, Inaccuracy, Mistake and Blunder. Mistake and Blunder are selected by default. Changes apply to unfinished game positions and preserve your progress. Reopen a previously trained game from Library → Survive and choose your side to classify moves missing from older versions. Standalone positions always remain available.

[Download the latest ARM64 APK](https://github.com/raiven4ever/minnow/releases/latest/download/Minnow.apk) · Android 7 or newer

## Development

For user-story work, start with the [Minnow development workflow](docs/DEVELOPMENT_PLAN.md). The [architecture map](docs/ARCHITECTURE.md) and [Android design guide](docs/DESIGN_SYSTEM.md) describe the current implementation. Story sources and work records are local to the primary checkout.

Use JDK 25, Android SDK 37, Python 3 and curl. From the project root run

```sh
./gradlew check assembleDebug
```

Android Studio and command-line builds run Gradle's `prepareEngines` task automatically. The first build needs internet access to download Stockfish for ARM64 and the Maia model. Gradle reuses verified files and fetches replacements if they are missing or fail the pinned SHA-256 checks in [tools/engines.py](tools/engines.py). With `--offline`, missing or invalid files stop the build.

Gradle uses `py -3` on Windows and `python3` elsewhere. To select another Python 3 executable, set `pythonExecutable` in your user Gradle properties (`~/.gradle/gradle.properties`). On Windows use `gradlew.bat` in place of `./gradlew`.

If Gradle selects an editor's Java runtime and reports a missing `jlink.exe`, point `JAVA_HOME` at a full JDK 25. In PowerShell you can limit discovery to that JDK for one build.

```powershell
.\gradlew.bat build --no-daemon '-Porg.gradle.java.installations.auto-detect=false' "-Porg.gradle.java.installations.paths=$env:JAVA_HOME"
```

For optional x86-64 emulator support see [engine build notes](docs/engines.md). Branch pushes and pull requests produce seven-day debug artifacts.

## Source map

The app uses the `io.github.raiven4ever.minnow` namespace. Java packages under [app/src/main/java](app/src/main/java/io/github/raiven4ever/minnow) have matching [JVM tests](app/src/test/java/io/github/raiven4ever/minnow).

| Package | Owns | May depend on |
| --- | --- | --- |
| `chess` | Positions, legal moves, notation, game results and PGN parsing | No other app package |
| `engine` | Evaluation, Stockfish, Maia and search coordination | `chess` |
| `training` | Extracting exercises from games and running Survival sessions | `chess`, `engine` |
| `android` | Controller, jobs, file handling, engine setup and SQLite | All three portable packages |

[MainActivity](app/src/main/kotlin/io/github/raiven4ever/minnow/MainActivity.kt) handles Android lifecycle and intents. [MinnowScreen](app/src/main/kotlin/io/github/raiven4ever/minnow/ui/MinnowScreen.kt) routes controller state to Home, PGN import and Survival screens. The board, shared components and theme live alongside those features in `ui/`.

## Android UI and language audit

Use Java for game rules, engine coordination, persistence and other non-Compose work. The Java `TrainingController` sends screen state to the Kotlin activity. The Android screens and chessboard live in `app/src/main/kotlin` and use Jetpack Compose.

The `audit` module adds fatal Android Lint checks to `lintDebug`, `check` and release lint. CI runs the detector tests and app lint before publishing artifacts. Run `./gradlew :audit:test lintDebug` for the audit alone.

- `KotlinRequiresCompose` requires direct Compose use in each Kotlin source file, including tests. Resolved annotations, types and API calls count. Comments, string literals and unused imports do not.
- `JavaForbidsCompose` keeps Compose references out of Java, including tests.
- `BackendForbidsUI` rejects Android view, widget and AlertDialog references in production Java.
- `PortableForbidsAndroid` and `PortableForbidsPlatform` keep Android APIs, app resources, platform services and UI out of `chess`, `engine` and `training`.
- `ChessForbidsEngine` keeps engine and training dependencies out of chess. `EngineForbidsTraining` keeps training dependencies out of the engine.

The audit checks file boundaries. Keep business logic out of composables during code review. When upgrading the Android Gradle plugin, update the matching lint dependencies in `audit/build.gradle`.

## Static analysis

Run `./gradlew staticAnalysis` from the repository root to generate HTML and XML reports in `build/reports/quality/`. The root `check` task and both GitHub workflows run the same analysis. Android CI keeps the reports as a separate artifact for seven days.

| Task | Scope |
| --- | --- |
| `pmdJava` | Java source and tests in the app and audit modules, using `gradle/pmd.xml` |
| `spotbugs` | Production Java bytecode from the debug app and audit module, at medium or higher confidence |
| `detekt` | Kotlin source and tests under `app/src`, using Detekt defaults with Compose exceptions in `gradle/detekt.yml` |

Any PMD, SpotBugs or Detekt finding fails `staticAnalysis`. Both `./gradlew check` and `./gradlew build` run it alongside tests and Android Lint, where warnings count as errors. Use `build` to also assemble debug and release APKs.

Run `./gradlew dependencyFreshness` on its own to review available dependency and plugin updates in `app/build/reports/dependency-freshness.html`. These advisory checks are separate so publishing a new version cannot break an unchanged build.

## Releases

Push a new version tag such as `v0.1.1` or run `gh workflow run release.yml --ref main -f version=v0.1.1`. The release workflow uses its run number as the Android version code. Keep the signing key and password backed up outside Git. The Actions secrets are MINNOW_KEYSTORE (base64 PKCS12, alias minnow) and MINNOW_PASSWORD.

The Unlicense covers original Minnow code. Third-party software and assets retain their respective licenses. See [credits](app/src/main/assets/CREDITS.txt), [engine sources](docs/engines.md) and [prototype artwork](docs/design/prototype/README.md).
