# Minnow

Practice positions from your own chess games on Android. Share a PGN or choose a file, select your username and start Survival. Stockfish 19 finds blunders during import and grades training moves at depth 16. While you think, Maia 3 predicts likely moves so Stockfish can check them in advance. Maia plays the opponent at 2000. Everything runs locally.

[Download the latest ARM64 APK](https://github.com/raiven4ever/minnow/releases/latest/download/Minnow.apk) · Android 7 or newer

## Development

Use JDK 25, Android SDK 37, Python 3 and curl. From the project root run

```sh
./gradlew :audit:test testDebugUnitTest lintDebug assembleDebug
```

Android Studio and command-line builds run Gradle's `prepareEngines` task automatically. The first build needs internet access to download Stockfish for ARM64 and the Maia model. Gradle reuses verified files and fetches replacements if they are missing or fail the pinned SHA-256 checks in [tools/engines.py](tools/engines.py). With `--offline`, missing or invalid files stop the build.

Gradle uses `py -3` on Windows and `python3` elsewhere. To select another Python 3 executable, set `pythonExecutable` in your user Gradle properties (`~/.gradle/gradle.properties`). On Windows use `gradlew.bat` in place of `./gradlew`.

For optional x86-64 emulator support see [engine build notes](ENGINES.md). Branch pushes and pull requests produce seven-day debug artifacts.

## Android UI and language audit

Use Java for game rules, engine coordination, persistence and other non-Compose work. The Java `TrainingController` sends screen state to the Kotlin activity. The Android screens and chessboard live in `app/src/main/kotlin` and use Jetpack Compose.

The `audit` module adds fatal Android Lint checks to `lintDebug`, `check` and release lint. CI runs the detector tests and app lint before publishing artifacts. Run `./gradlew :audit:test lintDebug` for the audit alone.

- `KotlinRequiresCompose` requires direct Compose use in each Kotlin source file, including tests. Resolved annotations, types and API calls count. Comments, string literals and unused imports do not.
- `JavaForbidsCompose` keeps Compose references out of Java, including tests.
- `BackendForbidsUI` rejects Android view, widget and AlertDialog references in production Java.

The audit checks file boundaries. Keep business logic out of composables during code review. When upgrading the Android Gradle plugin, update the matching lint dependencies in `audit/build.gradle`.

## Releases

Push a new version tag such as `v0.1.1` or run `gh workflow run release.yml --ref main -f version=v0.1.1`. The release workflow uses its run number as the Android version code. Keep the signing key and password backed up outside Git. The Actions secrets are MINNOW_KEYSTORE (base64 PKCS12, alias minnow) and MINNOW_PASSWORD.

The Unlicense covers original Minnow code. Third-party software and assets retain their respective licenses. See [credits](app/src/main/assets/CREDITS.txt) and [engine sources](ENGINES.md).
