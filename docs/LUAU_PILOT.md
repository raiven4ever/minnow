# Android Luau pilot results

**Recommendation — extend the SDK to another frequently revised screen only when its controls and actions already exist.** The pilot made copy and arrangement edits faster and let a second settings section reuse the first implementation. It did not measure the cost of a new control, a new business rule or long-term maintenance. Keep scheduling, storage and engine work in Java. Defer Rust and a Windows runtime.

## Scope and reproduction

The baseline was a separate checkout of revision `5108c5f`. The pilot used the same Windows machine, JDK 25, API 37 x86-64 emulator, Android debug variant and ADB connection. The emulator ran from a disposable read-only AVD instance. Both paths were warm before the ten matched edits. The timing run preceded final Java validation and static-analysis cleanup. The integrated build subsequently passed device checks.

For each row, start with the same empty Recall overview and change just the indicated text from its original value. The heading is displayed in uppercase. Restore the original declaration between comparisons. Use the [development guide](LUAU.md) to repeat the Luau path.

- **Baseline** — time from writing the Kotlin change through a warm Gradle `:app:assembleDebug`, ADB replacement install, launch, navigating back to Recall and confirmation of the new text in a UI Automator dump.
- **Luau visible** — time from writing the Luau change with the watcher running to the first changed screenshot of the app content. The comparison excluded the status and navigation bars. The accessibility check then confirmed the requested text. This includes screenshot polling latency.
- **Luau confirmed** — elapsed time through that same UI Automator text check. Use this column against the baseline for a common endpoint. The additional screenshot check on the Luau path makes the comparison conservative.

| Replacement text | Baseline confirmed, s | Luau visible, s | Luau confirmed, s |
| --- | ---: | ---: | ---: |
| Review queue | 13.47 | 0.58 | 2.80 |
| All caught up | 15.98 | 0.65 | 2.92 |
| Add puzzles from your library. | 16.18 | 0.65 | 2.94 |
| Your puzzles | 15.37 | 0.75 | 2.88 |
| See history and manage puzzles | 15.12 | 0.53 | 2.68 |
| Choose from library | 15.91 | 0.52 | 2.64 |
| Today’s queue | 16.66 | 0.51 | 2.62 |
| No puzzles due | 15.52 | 0.48 | 2.61 |
| Puzzle history | 40.39 | 0.51 | 2.66 |
| Add a game or position to begin. | 17.46 | 0.50 | 2.63 |
| **Median, from unrounded times** | **15.95** | **0.525** | **2.67** |

The ratio of the two confirmation medians was **5.97×**. All ten updated screens appeared within 0.75 seconds, with zero APK rebuilds, reinstalls or host edits on the Luau path. This compares against the Gradle and ADB workflow. Android Studio Live Edit was not measured. The 40.39-second baseline outlier is included. These measurements cover visible text changes, not total feature delivery time.

## Reuse and failure handling

- Built the first debug APK with Daily limits. Added Puzzle order as a single Luau file and sent it to that same running APK. A temporary change to its hint appeared, then the original hint returned on reload. There were zero SDK or host changes to enable that second slice. The later overview integration added its own typed constructor and Java binding.
- In a separate untimed pass, reversed the first two Daily limits fields, moved Review order to the top of Puzzle order, moved Due before New and moved Study now above Browse puzzles. Verified the resulting positions through the emulator accessibility tree. Restored the original layout after each edit.
- A truncated development transfer exposed Windows ADB binary input handling. The watcher now sends Base64 into an app-private temporary file and atomically renames the decoded archive. A duplicate REVIEWS entry was rejected with the offending module path. The prior layout and an unsaved 7 remained visible. A subsequent valid hint change rendered with the same draft.
- Verified the Luau language server returned both `section` and `overview` for `Recall.` in the real workspace. The pinned analyzer accepted all four modules. No Luau tests, test framework or per-feature fixture directory were added.

## Verification and self-review

| Check | Result |
| --- | --- |
| Android build | `.\gradlew.bat build :app:assembleDebugAndroidTest lintRelease --continue` passed with two workers. 18 tasks ran and 132 were up to date. A separate Gradle home under `.gradle/recall-verify` avoided corrupt release transforms in the default cache. |
| Java tests and audits | `.\gradlew.bat -p core check` passed. Reports show 94 core tests, one Android debug JVM test and six audit tests passing. The integrated run reran core tests and reused the Android and audit results. PMD, SpotBugs and Detekt each reported zero findings. Both lint reports were clean. `python tools/boundaries.py` passed with negative fixtures. |
| Windows | `.\desktop\gradlew.bat -p desktop build` passed all eight tests. The running desktop client had occupied pairing port 47591. Once the port was available, the unchanged standard suite passed, including manual pairing and TLS pairing and revocation. |
| Packaging | Inspected the ARM64 and x86-64 debug and unsigned release APKs. Each contained the platform library with the JNI entry point and four matching bundled modules. The file observer was present only in debug. Uncompressed libraries were about 1.1 MiB each. |
| Android integration | Installed the debug and instrumentation APKs. The existing `AnalysisBenchmark` instrumentation with `-e library true` passed migration, membership, duplicate, selected launch, Survival, last played, bot and Recall checks. |
| Settings | Back discarded the current section. Reset restored defaults. Done and Save persisted New today only = 7 alongside daily limits 20 and 200. Puzzle order kept Newest first. Verified values after force-stop and restart. |
| Overview | Checked empty and limited messages, a ready card with oriented board preview, Study now, Give up → Again, Back, a decreasing learning countdown and Undo returning the card to ready. Checked Browse puzzles, Statistics, Back and Open library. Used temporary local review data on the disposable emulator. |

The SDK tests exercise malformed and oversized responses, field membership, duplicates, ordering, immutable bindings, stale callbacks, close, failed native loading, recovery and queue state precedence. The emulator exercised the real JNI binding. The native and Java fallback descriptions must stay consistent with the shipped composition. Check them when changing defaults.

The pilot leaves the existing Windows UI, FSRS model, stored schema, training rules and sync protocol in place. ARM64 packages were inspected but no physical ARM64 device was available. Release execution, physical-device latency, Live Edit comparisons and extended accessibility testing remain unmeasured.
