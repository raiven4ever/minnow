# Minnow engine builds

The app runs offline. Both APKs contain a native UCI executable and the same Maia model. Android extracts the executable into the installation directory through legacy JNI packaging. The app copies the model to its own cache on first use.

## Shared configurations

Open Settings from Home or Play modes. The About row displays the installed version. Use Engines to name a configuration or duplicate an existing one. You can also edit a configuration from a role picker. Saving the editor updates that identity immediately across features. Save on Settings or Done in Analysis applies role assignments separately. Back discards pending assignments. To remove a configuration in use, assign another one first.

| Engine | User controls | Compatible roles |
| --- | --- | --- |
| Stockfish 19 | Skill 0-20, depth, milliseconds or nodes, threads and hash | Play, Analysis, Survival opponent and Survival scoring at skill 20 |
| Patricia 5.1 | Skill 1-21, depth, milliseconds or nodes, threads and hash | Play, Analysis, Survival opponent and Recall at skill 21 with a depth limit |
| Maia 3 | Elo 800-2400 and temperature above zero through 2 | Standard chess play, Analysis and Survival opponent |

The old Analysis label “Minnow” meant Maia 3 at 2000 Elo and temperature 1. The built-in Maia configuration makes that identity explicit. Fischer Random pickers omit Maia. If a saved standard-chess role uses Maia, a Fischer Random position falls back to the scoring configuration. Full-strength Stockfish gives scores in standard Analysis. Other profiles suggest a move. Automatic replies start off.

Saved configurations use stable IDs. The original Survival search limit initializes the scoring profile. Other saved limits, move filters, game saving preferences and named custom bots remain available. Only calibrated presets carry rating estimates. Copying one creates an unrated configuration. A resumed rated game retains its original calibration.

## Survival window

Adaptive starts at 100 and uses the saved effective window. An accepted move adds one. A mistake changes the window to the greater of 10 and 90% of its previous value plus one. At adaptive size 10 the goal is one move. Otherwise the goal is the ceiling of log(0.5) divided by log(1 - 10 / size). Sizes 100 and 200 give streak targets of 7 and 14. Frozen takes a streak target directly, with a minimum of 1 and a default of 7. A saved v0.9.0 window retains its equivalent streak target. Returning to Adaptive resumes its previous window and saved target while retaining the played line.

## Stockfish 19

The [official Android arm64 archive](https://github.com/official-stockfish/Stockfish/releases/download/sf_19/stockfish-android-arm64-universal.tar.gz) contains the ARM executable and the source tree used for x86-64. Its SHA-256 is `ebb24051aa4a222b4daaf049b882ecf1163d370c128fe02316602643f4d5e426`. The ARM executable was copied unchanged to the arm64-v8a JNI directory as `libstockfish.so`.

For x86-64, unpack that archive and place [the default network](https://media.githubusercontent.com/media/official-stockfish/networks/master/nn-1a298aa575a0.nnue) in the extracted Stockfish src directory. Verify SHA-256 `1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2`. Run these commands in that directory with ANDROID_NDK_HOME pointing to Windows NDK r28c.

```powershell
$src = Get-ChildItem *.cpp,nnue/*.cpp,nnue/features/*.cpp,syzygy/*.cpp | Select-Object -ExpandProperty FullName
& "$env:ANDROID_NDK_HOME/toolchains/llvm/prebuilt/windows-x86_64/bin/clang++.exe" --target=x86_64-linux-android24 -std=c++17 -fno-exceptions -O3 -DNDEBUG -DIS_64BIT -DUSE_SSE2 -DUSE_SSSE3 -DUSE_SSE41 -DUSE_POPCNT '-msse4.2' -mpopcnt -static-libstdc++ -fPIE -pie -s '-Wl,-z,max-page-size=16384' -o libstockfish.so $src
```

Put the resulting executable in the x86_64 JNI directory. Keep both ABI builds separate. ARM translation on the x86-64 emulator crashed when running the standalone ARM executable.

## Maia and scoring

- [Maia 3 reference](https://github.com/CSSLab/maia3/tree/1e13597c42d4858b7cfd7cfdae01e297263364b2) with self/opponent ratings 2000/2000 for replies and 1600/2000 for predictions. The 5M ONNX export comes from [maia3-js 0.2.0](https://registry.npmjs.org/maia3-js/-/maia3-js-0.2.0.tgz), member `package/models/maia3_5m.onnx`, SHA-256 `f7bd01b3e41dceb5e93eb9f4c61e9c4db8b35411effd1d8c984b006cd74bb804`.
- [Lichess judgments](https://github.com/lichess-org/lila/blob/9755ac6263a82997aa39c3c23808a4db04d8da93/modules/tree/src/main/Advice.scala), [accuracy](https://github.com/lichess-org/lila/blob/9755ac6263a82997aa39c3c23808a4db04d8da93/modules/analyse/src/main/AccuracyPercent.scala) and [win percentage](https://github.com/lichess-org/scalachess/blob/19e9ef9fb99d2bb4dff8968d733335850f4a99d1/core/src/main/scala/eval.scala) are pinned independently of Stockfish.
- The optional [EngineCheck](../core/src/test/java/io/github/raiven4ever/minnow/engine/EngineCheck.java) main class accepts an executable path and an ONNX file path. Run `io.github.raiven4ever.minnow.engine.EngineCheck` with the desktop ONNX Runtime JAR on the classpath. Windows testing used 1.20.0 after the newer desktop DLL failed to initialize. The Android APK uses 1.23.2 and was tested directly on the emulator.

## Survival analysis

Each player turn uses the saved Survival limit for all searches from the same root and history. Stockfish first considers all legal moves. Maia ranks the remaining moves, then Stockfish checks each independently until the queue is complete or the player submits a move or leaves the turn. Submission lets the best-move or matching search finish, stops an unrelated search and requests any missing score. No speculative scores are written to storage. PGN import independently uses 40,000 nodes per search.

Game settings remembers one value per mode. Depth is selected initially.

| Mode | UCI command | Initial value | Range |
| --- | --- | ---: | ---: |
| Time (ms) | `go movetime` | 1,000 | 1–60,000 |
| Depth | `go depth` | 16 | 1–30 |
| Nodes | `go nodes` | 40,000 | 1–100,000,000 |

Depth requires an exact score at the requested depth and agreement with the final best move. A time or node cutoff can interrupt an iteration, so Minnow uses the last exact score with its own principal variation. Restricted searches require the specified move in both the variation and the final response.

Survival has no overall queue deadline. During both background analysis and grading, Stockfish runs to the selected limit. Only Time mode limits the search duration. The engine gets one second to answer an explicit stop request. A separate 45-second watchdog protects startup, UCI synchronization and import. The standalone Analysis screen retains its own 15-second timeout. If grading fails, retrying the pending move leaves the streak unchanged until a final grade is available.

### Android benchmark

With a debug test device connected, run the following from the repository root. Use a device with a compatible debug signing key or a separate emulator to avoid disturbing a release installation.

```sh
./gradlew installDebug installDebugAndroidTest
adb shell am instrument -w io.github.raiven4ever.minnow.test/io.github.raiven4ever.minnow.session.AnalysisBenchmark
adb logcat -d -s Minnow:D
```

The test uses the same ten positions and one seeded Maia 1600 move per position at each depth, submitted after two seconds. Timings below are milliseconds from one x86-64 API 37 emulator run. Grade latency includes cancellation and worker scheduling, excluding storage, rendering and animation. Search columns show medians for completed searches. P90 uses nearest rank.

| Depth | Ready | Median grade latency | P90 | Worst | Best-move search | Candidate search | Prediction | Cancellations |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 14 | 10/10 | 1 | 2 | 4 | 139 | 86 | 14 | 8 |
| 16 | 9/10 | 0.5 | 5 | 191 | 313 | 230 | 15 | 9 |
| 18 | 6/10 | 3 | 735 | 2041 | 657 | 434 | 12 | 7 |

All 30 trials completed without engine failures. Depth 16 matched all ten depth-18 survival decisions. Depth 14 changed one. The first prediction took 322 ms including model startup. This small sample does not establish phone performance or grading equivalence. Check the limits, battery drain and thermal behavior during extended sessions on physical ARM64 hardware before release.

## Before distribution

The project UNLICENSE does not cover third-party components. Keep the notices under assets, prepare the matching Stockfish source, network and build instructions for recipients, and confirm the rights for the Maia weights, conversion, reference code, other dependencies and any embedded Gotham faces. The [Maia model card](https://huggingface.co/UofTCSSLab/Maia3-5M) distinguishes the paper's license from code and weights. The included debug builds are for local testing.

## Bot play and Recall

The runtime registry in `assets/calibration.txt` contains all 594 supplied estimates. Regenerate it with `python tools/calibration.py` after preparing the model and placing the original snapshot in `docs/all-bots.json`. The script checks model identity and fixed parameters. The Windows calibration is an estimate on Android. Edited profiles have no calibrated rating.

[Patricia source](https://github.com/Adam-Kulju/Patricia/tree/a2169f30ed4bb53a1d7ad98b2a105f09ffa2ecb8) supplies the two PIE executables packaged as `libpatricia.so`. Keep the Patricia and Fathom notices. From the upstream engine directory, build with Android NDK r28c Clang for each target (`aarch64` for arm64-v8a and `x86_64` for x86_64). Copy the result into the matching `app/src/main/jniLibs` directory.

```sh
clang++ --target=${target}-linux-android24 src/patricia.cpp src/fathom/src/tbprobe.c -O3 -DNDEBUG -std=c++20 -ffast-math -static-libstdc++ -fPIE -pie -s -Wl,-z,max-page-size=16384 -o libpatricia.so
```

Preparation requests every legal move at the configured depth (default 6). If Patricia reports incomplete scores or another line beats its own bestmove, retry up to four additional depths. Each attempt uses its own complete set of scores. Fail without enrolling the card if none agrees. Existing answers never trigger this search.

## Windows x64

[Windows packaging](../tools/windows.ps1) verifies the [Stockfish 19 universal Windows archive](https://github.com/official-stockfish/Stockfish/releases/tag/sf_19), [Patricia 5.1 x86-64-v2](https://github.com/Adam-Kulju/Patricia/releases/tag/5.1) and the same Maia model used on Android. The [Windows credits](../desktop/src/main/resources/CREDITS.txt) and license texts are bundled in the installer. The packaged runtime uses ONNX Runtime 1.20.0. The smoke test checks a PGN blunder, a Maia reply and a Patricia Recall answer before MSI creation.
