# Runtime comparison with v0.6.0

Run from the repository root on a quiet Windows machine with an unlocked desktop. Leave Minnow in front, fully visible and untouched while its windows open and close. Keep power mode, display scale and machine load stable. Avoid concurrent builds. Set JAVA_HOME to the project JDK and ANDROID_HOME to the Android SDK. Use the normal release build dependencies, the x86_64 Stockfish binary from the frozen reference, SDK platform 37.0, build tools 36.0.0 and the Medium_Phone_API_37.0 AVD. Leave emulator port 5588 free.

```powershell
py -3 tools/test_benchmark.py
py -3 tools/benchmark_runtime.py
```

The default is 10 alternating pairs per platform, 20 actions per interaction type per launch and 15 seconds idle. For a quick equipment check use `--pairs 2 --events 4 --idle 10`. Use `--platform windows` or `--platform android` for troubleshooting. Missing platforms leave the overall result unresolved unless a regression is found. Supply `--engines PATH` if desktop/build has no packaged Minnow engines folder containing stockfish.exe, patricia.exe and maia3_5m.onnx.

The printed directory under build/runtime-benchmarks contains raw.json, summary.json, logs and disposable build products. Retain raw.json to recompute the comparison with `py -3 tools/benchmark_runtime.py --report PATH_TO_RAW_JSON`. The script is separate from migration verification. It reads the frozen pin and exports a fresh reference into the run directory. It never updates the baseline.

## What is compared

* Windows runs both Gradle installDist distributions under the same JVM with the same engine files. The observer invokes the real desktop entry point in each fresh JVM. Package bytes are the sum of application and dependency JARs including bundled resources, excluding the common JVM and external engine files. This measures distribution payload, not installer compression.
* Android runs both x86_64 assembleRelease APKs on one disposable read-only emulator instance. Both APKs and the separate driver use the same temporary certificate. Size is measured before signing. Results describe the emulator and cannot establish phone performance.
* The archived release creates a single SQLite fixture with 1,000 PGN games. Each launch gets a fresh copy under isolated LOCALAPPDATA or seeded app storage. Android force-stops the app after seeding. Cold means a new process with OS caches retained. Launch order alternates reference first and rewrite first.
* Startup ends at an enabled, painted Home play button. Navigation alternates Play modes and Back. Board actions alternate e2 and d2 selections in Analysis. Library time ends when the first expected fixture row appears. These measure accessibility action dispatch through observed screen response, including observer overhead and display sampling. They exclude physical input latency. A visible first row does not establish that every off-screen row has painted.
* At idle on Home, sum working set on Windows or RSS on Android across the application and its descendants. Shared pages may count more than once. CPU is the change in total process CPU seconds divided by elapsed seconds times 100, where one busy core is 100%. The two snapshots include PIDs and CPU counters. A changed tree or missing Windows rewrite lute.exe invalidates resource results. Children born and gone between snapshots are invisible. These samples describe steady state, not peak memory.
* The separate Windows SDK diagnostic counts calls and frame bytes for one Library render at each dataset size. It does not contribute to timing or verdicts. Counts alone cannot attribute elapsed time to IPC.

## Decision rule

Each launch contributes one observation per metric. Interaction observations use the nearest-rank p95 within that launch. Reports give means, sample variance, standard deviation and relative variability, plus rewrite minus reference in native units and percent when defined. A deterministic 10,000-resample paired bootstrap gives a 95% interval for the mean difference across launches. Intervals apply individually. Short series and changing machine load limit precision.

There is zero regression allowance. An interval entirely above zero is a regression. An upper bound at or below zero with evidence of improvement passes. An interval spanning zero or only exact ties is inconclusive. Missing evidence, fewer than ten complete pairs, fewer than twenty actions per interaction type or less than ten seconds of idle observation cannot certify the corresponding result. Increase pairs or events for noisy measurements. Do not discard slow runs.

Exit 1 indicates at least one runtime regression. Exit 2 indicates unresolved evidence with no established regression. Exit 0 requires all six runtime metrics to pass on both platforms. No metric offsets another. Package size is informational.
