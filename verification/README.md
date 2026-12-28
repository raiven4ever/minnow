# Minnow migration verification

The reference is [v0.6.0](https://github.com/raiven4ever/minnow/releases/tag/v0.6.0), published December 25, 2026. Its [source commit](https://github.com/raiven4ever/minnow/commit/1ae3c2fbbbc0bef470440d1bd585c74e57aab9f6) is pinned independently of the current branch. The [manifest](v0.6.0/manifest.json) records code size, test identities, Android navigation steps, image digests and the x86 engine digest.

## Run from the repository root

```powershell
py -3 tools/baseline.py
py -3 tools/verify_migration.py --fast
py -3 tools/verify_migration.py
```

The first command verifies the locked manifest and all PNGs. The fast command adds source checks. The full command also builds the Android debug APK and Windows JAR, reruns core and desktop tests, compares bundled modules with the workspace and captures fresh screenshots. Exit 0 means the requested checks passed, 1 means a mismatch and 2 means verification could not finish. A fast pass leaves runtime parity unverified.

For the full run use Windows x64, Python 3.10+, Git, a JDK with JAVA_HOME set, Android SDK with ANDROID_HOME set, the project's native toolchains and the x86_64 Stockfish fixture at `app/src/main/jniLibs/x86_64/libstockfish.so`. The release Gradle build omits the emulator APK without that engine. The existing pairing tests need port 47591 available. The runner starts its own read-only emulator on port 5586 and refuses to use an existing device. Allow several minutes for a cold start. Evidence goes under `build/verification/`.

Run `py -3 tools/parity.py --compare <run-directory>` to inspect stored results. This cannot certify a newer checkout. Run `py -3 tools/test_verification.py` to exercise the checker itself. The intentionally mismatched image should fail comparison inside the passing test.

## Fixed checks

- Report language distribution and production size for context only. The reference has 14,158 lines. The report breaks out SDK bindings and includes them in the Luau total.
- Run the ownership checks in `tools/ownership.py`. Review application decisions, rendering, SDK boundaries, VM integration and tooling against [the review record](OWNERSHIP.md). Record concrete evidence for each language and for both hosts. After examining changed production files, update the reviewed SHA-256 printed by the fast check. The digest detects stale reviews. It cannot establish correctness or replace reading the implementation.
- Count nonblank physical code lines with comments stripped in core, app and desktop main sources, app release sources, shared, native and luau. Exclude tests, debug helpers, tooling, known generated and vendor directories. See `tools/luau_share.py` for the exact roots and extensions. Production source moves, embedded data, generated declarations and formatting tricks need review.
- Look for .lua and .luau files in tracked and nonignored new files outside luau. Require strict .luau modules under features, shared or sdk and the shared entry point luau/main.luau. Check common test file and test call conventions. Git-ignored build output is outside this scan. Packaging compares paths and uncompressed source bytes in both features.zip files. This does not prove both hosts execute every module.
- Apply the repository platform boundary audit. Flag Android and Windows Kotlin feature files sharing 12 consecutive normalized lines across both main source trees. The reference recorded 22 matching file pairs. Require zero. This heuristic can flag shared rendering patterns and miss renamed or reorganized logic.
- Require all 95 release JUnit cases to remain present and pass. The full run also runs new core and desktop tests. Test renames require review. Verify both the Android navigation trace and decoded screenshot pixels. A pixel counts as changed if a channel differs by more than 8. Fail above 0.05% changed pixels in any image. Ignore the top 4% of Android screenshots for the system status bar.

See [the migration results](RESULTS.md) for verification evidence, benchmark intervals and unresolved concerns.

## Reference coverage

The release was built separately from a Git archive. Android uses the release source's x86_64 debug variant because the published APK targets ARM64. The AVD is Medium_Phone_API_37.0, Android 17 build CE2A.260420.051.A2, 1080 × 2400 pixels at 420 dpi. The trace covers Home, Play modes, Reduced Material, Recall, settings, daily limits, statistics, Library and back navigation.

Windows uses the release's offscreen Compose RenderTest with Home and Survival at 1024 × 640 and 1440 × 900. Desktop tests include pairing, revocation and conflicting progress. These checks do not cover the MSI installer, live window input, every game flow, animations, perceived latency or every reload scenario. Manually review these and SDK usability before accepting migration parity.

## Keeping the reference fixed

Normal runs never rewrite the reference. Keep verification files under review separately from application changes. To reproduce the release in a new directory use `py -3 tools/baseline.py --capture build/reproduced-v060`. This requires the pinned commit locally. Capture refuses an existing destination. Changing the expected reference requires a separate deliberate update to the manifest, reference images and lock in `tools/baseline.py`.
