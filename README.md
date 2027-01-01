# Minnow

Practice positions from your own chess games on Android and Windows. Share a PGN or choose a file, select your username and start Survival. Stockfish 19 classifies your moves during import and grades training moves at depth 16 by default. While you think, Maia 3 predicts likely moves so Stockfish can check them in advance. Maia plays the opponent at 2000. Everything runs locally.

In **Home → Settings → Survival analysis**, select Time (milliseconds), Depth or Nodes. Edit any of the three values and tap Save. Minnow remembers all three and applies the selected limit to each Stockfish search. While you think, it works through the remaining legal moves in Maia’s predicted order. Only Time mode imposes a time limit. High depth and node settings can increase grading time and battery use. PGN import keeps its own 40,000-node limit.

The working tree also includes a Library for PGNs and FENs, standalone Analysis, bot games and Recall. Use Play for Standard, Fischer Random, saved opening lines, custom setups and reduced material. Survival mistakes can enter Recall automatically. You can also add a game or one displayed position. Recall evaluates each attempt live with Stockfish by default. See [personal training](docs/PERSONAL_TRAINING.md) for decks, opening search, linked games and player identities. Completed bot games appear in Library → Games by default. Choose Settings → Manual to save individual games instead. Use Export .pgn to write a file or Share PGN to send the moves as text.

**Last played** on Home opens setup for your most recent finished bot game, even with manual saving. It remembers the starting position, side and rated choice. Fischer Random draws a new board. Standard uses the existing Play Standard button. A paused game takes priority until you finish it. To hide the shortcut, turn off **Edit shortcuts → Show last played mode** and tap **Save shortcuts**.

**Home → Settings → Survival moves** lets you choose any combination of Best, Excellent, Good, Inaccuracy, Mistake and Blunder. Mistake and Blunder are selected by default. Changes apply to unfinished game positions and preserve your progress. Reopen a previously trained game from Library → Survive and choose your side to classify moves missing from older versions. Standalone positions always remain available.

[Download the latest ARM64 APK](https://github.com/raiven4ever/minnow/releases/latest/download/Minnow.apk) · Android 7 or newer

[Download the Windows x64 installer](https://github.com/raiven4ever/minnow/releases/latest) for Windows 10 or 11. The MSI includes Java and the chess engines. It is unsigned, so Windows may show a SmartScreen warning. Compare the result of `Get-FileHash .\Minnow-0.7.0-windows-x64.msi` with the matching SHA-256 file before installation.

## Survival practice

Choose **Survive** on Home to train from a game, a position, or one of three chess phases. Pick White, Random or Black. If the other side moves first, Minnow plays that move for you. From Library, **Survive** opens setup with a Global or Custom streak target. Each entry keeps its own target. Choose Global again to follow your Adaptive or Frozen settings.

Open **Library → Collections** to see Middlegames and Endgames. Unlock a collection to paste a FEN or remove a position, then relock it. Manual positions stay until you remove them.

In **Settings**, search for a control or open **Survival / Recall** to choose which mistakes become puzzles. Automatic enrollment starts on for inaccuracies, mistakes and blunders. [Training workflows and defaults](docs/SURVIVAL.md) cover material generation, phase boundaries, limits and storage.

## Survival playback

Open a game in Library and choose Survive. An unfinished game resumes. A finished game starts a fresh attempt for the selected side and move grades. At the end of a game, choose **Play again** to repeat it or continue to the next queued position if one is available.

Open **Survival queue** on Home or during your turn. **Remove from queue** keeps the game and its progress in Library. Choose Survive in Library to add it back.

Under **Settings → Survival → Queue playback**, turn on **Shuffle positions** for random order without repeats within a pass. **Loop queue** automatically advances after 2.5 seconds and repeats the positions played in that pass until you select **Done**. Both settings default to off and persist on this device. Done ends the current run and keeps your loop preference.

## Sync a phone and PC

1. Put both devices on the same private network. Open **Home > Sync > Pair phone** on Windows.
2. In **Home > Sync** on Android, grant local network access if requested. Scan the QR code, or tap **Find nearby PC** and confirm the matching six digits on both devices. Keep the QR code private.
3. Leave both apps open to exchange changes automatically. **Sync now** checks for changes and **Unpair** removes access. To pair again, unpair on both devices. The PC uses TCP and UDP port 47591. Guest Wi-Fi with client isolation can prevent pairing.

One paired phone and PC exchange Library items, collections, favorites, shortcuts, bots, ratings, paused games, Survival attempts, Recall cards, review history and training preferences. Engine limits, queue preferences, per-entry overrides, phase pools, active phase runs, linked caches, player identities and deck organization stay local. Keep both device clocks accurate. The latest edit wins per card or attempt. If a game forks, the newer continuation keeps the rating and the other line goes into the Library as an unrated copy. To see changes on an already open board, return Home and reopen it.

## Windows development

Use JDK 25 x64 and Python 3. The desktop and core builds run without an Android SDK. From the repository root run

```powershell
.\desktop\gradlew.bat -p desktop build
.\desktop\gradlew.bat -p core check
py -3 tools/boundaries.py
.\tools\windows.ps1 -Version 0.7.0
```

Packaging requires WiX 3.14 on PATH, a JDK 25 with a signed Windows launcher, curl and tar. The script verifies downloads, bundles a Java runtime with jlink and builds the per-user MSI and checksum under `desktop/build/release-0.7.0`. Desktop and Start menu shortcuts open Minnow with the bundled javaw.exe. The release check reads the MSI tables, verifies the launcher signature and exercises Home and all three engines offscreen. Upgrades move the database, SQLite sidecars and preferences into `%LOCALAPPDATA%\MinnowData` before older installers remove their application directory. The MSI itself and some third-party binaries remain unsigned. Windows may evaluate each separately. Drop a PGN on Home to import into the Library. Ctrl+O starts a Survival import. Escape goes back and Left/Right navigate analysis.

## Development

For user-story work, start with the [Minnow development workflow](docs/DEVELOPMENT_PLAN.md). The [architecture map](docs/ARCHITECTURE.md) and [Android design guide](docs/DESIGN_SYSTEM.md) describe the current implementation. Story sources and work records are local to the primary checkout.

Use JDK 25, Android SDK 37, NDK r28c (28.2.13676358), Python 3 and curl. Set `ANDROID_HOME` to the SDK directory or point `ANDROID_NDK_HOME` at the NDK. From the project root run

```sh
./gradlew check assembleDebug
```

For [shared Luau development](docs/LUAU.md), run `.\desktop\gradlew.bat -p desktop run` on Windows. Saved changes reload automatically. The optional Android debug watcher is `py -3 tools/luau_dev.py`. Android builds download pinned Luau sources and analysis tools on first use.

Android Studio and command-line builds run Gradle's `prepareEngines` task automatically. The first build needs internet access to download Stockfish for ARM64 and the Maia model. Gradle reuses verified files and fetches replacements if they are missing or fail the pinned SHA-256 checks in [tools/engines.py](tools/engines.py). With `--offline`, missing or invalid files stop the build.

Gradle uses `py -3` on Windows and `python3` elsewhere. To select another Python 3 executable, set `pythonExecutable` in your user Gradle properties (`~/.gradle/gradle.properties`). On Windows use `gradlew.bat` in place of `./gradlew`.

If Gradle selects an editor's Java runtime and reports a missing `jlink.exe`, point `JAVA_HOME` at a full JDK 25. In PowerShell you can limit discovery to that JDK for one build.

```powershell
.\gradlew.bat build --no-daemon '-Porg.gradle.java.installations.auto-detect=false' "-Porg.gradle.java.installations.paths=$env:JAVA_HOME"
```

For optional x86-64 emulator support see [engine build notes](docs/engines.md). Branch pushes and pull requests produce seven-day debug artifacts.

## Source map

The app uses the `io.github.raiven4ever.minnow` namespace. Both Gradle builds consume [core](core/src/main/java/io/github/raiven4ever/minnow) with its [JVM tests](core/src/test/java/io/github/raiven4ever/minnow). The [boundary audit](tools/boundaries.py) runs negative fixtures and checks both apps and core for forbidden imports, qualified names and Gradle references.

| Package | Owns | May depend on |
| --- | --- | --- |
| `chess` | Positions, legal moves, notation, game results and PGN parsing | No other app package |
| `engine` | Evaluation, Stockfish, Maia and search coordination | `chess` |
| `training` | Extracting exercises from games and running Survival sessions | `chess`, `engine` |
| session | Shared controllers, database schema, scheduling and LAN sync | chess, engine, training |
| android | Android storage, file handling, lifecycle and engine setup | core |
| desktop | Windows UI, files, SQLite JDBC, pairing identity and engine paths | core |

[main.luau](luau/main.luau) routes the shared features. [MainActivity](app/src/main/kotlin/io/github/raiven4ever/minnow/MainActivity.kt) and the [Windows host](desktop/src/main) bootstrap the workspace and handle platform lifecycle. The [shared Compose renderer](shared) displays SDK frames on both platforms.

## Android UI and language audit

Keep interaction and feature composition in strict Luau. Use Java for rules, engine coordination, validation and persistence. Kotlin hosts and renderers use Compose.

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
| `pmdJava` | Java source and tests in core, app and audit, using `gradle/pmd.xml` |
| `spotbugs` | Production Java bytecode from core, the debug app and audit module, at medium or higher confidence |
| `detekt` | Kotlin source and tests under `app/src`, using Detekt defaults with Compose exceptions in `gradle/detekt.yml` |

Any PMD, SpotBugs or Detekt finding fails `staticAnalysis`. Both `./gradlew check` and `./gradlew build` run it alongside tests and Android Lint, where warnings count as errors. Use `build` to also assemble debug and release APKs.

Run `./gradlew dependencyFreshness` on its own to review available dependency and plugin updates in `app/build/reports/dependency-freshness.html`. These advisory checks are separate so publishing a new version cannot break an unchanged build.

## Releases

Push a new version tag such as `v0.1.1` or run `gh workflow run release.yml --ref main -f version=v0.1.1`. The release workflow uses its run number as the Android version code. Keep the signing key and password backed up outside Git. The Actions secrets are MINNOW_KEYSTORE (base64 PKCS12, alias minnow) and MINNOW_PASSWORD.

The Unlicense covers original Minnow code. Third-party software and assets retain their respective licenses. See [credits](app/src/main/assets/CREDITS.txt), [engine sources](docs/engines.md) and [prototype artwork](docs/design/prototype/README.md).
