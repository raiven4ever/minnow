# Composing Recall features in Luau

Edit a feature in [luau/features/recall](../luau/features/recall). Android evaluates it once when loading a bundle. The SDK supplies the field behavior and live queue data. The output is a screen description that Compose can use repeatedly.

| Change | Edit |
| --- | --- |
| Daily limits hint or field order | [limits.luau](../luau/features/recall/settings/limits.luau) |
| Puzzle order hint or field order | [order.luau](../luau/features/recall/settings/order.luau) |
| Queue heading, messages, counts and actions | [overview.luau](../luau/features/recall/overview.luau) |
| Typed constructors and field IDs | [Recall SDK](../luau/sdk/Recall.luau) |
| Constraints, defaults and stored values | [RecallOptions](../core/src/main/java/io/github/raiven4ever/minnow/training/RecallOptions.java) |

## One-command edit loop

Install the [Android prerequisites](../README.md#development), including NDK r28c. The SDK Manager package is `ndk;28.2.13676358`. Make sure `adb` is on PATH or set `ANDROID_HOME`. Build and install a debug APK on a development device once with `.\gradlew.bat :app:installDebug`. Use a separate emulator if the device already has a release installation. The [x86-64 engine](engines.md) is required for the emulator APK. Open the app and go to Recall.

From the repository root on Windows, run

```powershell
py -3 tools/luau_dev.py
```

On Linux or macOS use `python3` in place of `py -3`. With multiple targets append `--serial emulator-5586`, substituting the development serial from `adb devices`. Save a change to the overview heading. The watcher runs strict analysis, bundles the SDK and features together and transfers them over ADB into private debug storage. It requires no Gradle build, application restart or server. Stop with Ctrl+C.

- Use `py -3 tools/luau_dev.py --once` to send a single revision. Each new activity starts from packaged assets. After a restart, save again or resend.
- Run `py -3 tools/luau_build.py` for standalone analysis. In an editor with [Luau LSP](https://github.com/JohnnyMorganz/luau-lsp), open `luau/` as the workspace. The [.luaurc](../luau/.luaurc) alias resolves `@minnow/Recall` directly to its typed implementation. Type `Recall.` to complete `section` or `overview`.
- The watcher prints analysis and transfer errors. A successful transfer means Android received the bundle. Check `adb logcat -s MinnowLuau` for acceptance or rejection. A repeated field, for example, identifies the module and field by name. A failed load leaves the current snapshot and draft intact. Correct the declaration and save again.
- Use the same Gradle commands as other Android changes after editing Java, Kotlin, C++ or the host contract. Release builds contain only the packaged modules and omit the file observer.

## Author a slice

Start with one user capability per file. Use `--!strict` and the SDK import. A new module in `features/recall/settings/` may configure any existing section that has no other declaration. For example, this is how a future Learning section could reuse its current fields.

```lua
--!strict
local Recall = require("@minnow/Recall")

return Recall.section({
    id = "LEARNING",
    hint = "Separate steps with spaces, e.g. 1m 10m. Use s, m, h or d. Leave blank for FSRS timing.",
    fields = { "LEARN", "RELEARN", "LEECH", "ACTION" },
})
```

Gradle and the watcher discover modules recursively. No registration edit is needed for another existing section. Include each field belonging to the section exactly once. The SDK resolves labels, options, validation and defaults from Java. Drafts use field IDs so a change in order keeps unsaved input attached to the same field. Back discards the current section, Reset restores its defaults, Done keeps changes in the draft and Save persists the whole draft.

The overview is a single composition. Include the three count IDs and three action IDs exactly once each. The SDK resolves the view in priority order from the live queue.

| Condition | What the user gets |
| --- | --- |
| A first card exists | Oriented preview, ready message and Study now |
| Learning remains | Waiting message and live countdown |
| Daily limits hide cards | Limited message and Open library |
| Otherwise | Empty message and Open library |

Browse opens history. Undo only appears with a review event. A hidden-card count can coexist with a ready card. Navigation, timers, board rendering and the eligibility check when a player taps Study now stay in Android and Java. Never encode queue priority or reimplement scheduling in Luau.

Use only the typed SDK. Cross-feature imports, arbitrary modules, I/O and Java object access are unavailable. There is no shared helper layer in the pilot. If a change needs a new capability, add its contract, validation, implementation and Java tests to the SDK or host before using it in a feature. Keep all automated tests outside Luau. Run the integrated app to check the result, especially after changing copy or order.

## Runtime and build

1. [MainActivity](../app/src/main/kotlin/io/github/raiven4ever/minnow/MainActivity.kt) creates [LuauRuntime](../app/src/main/java/io/github/raiven4ever/minnow/android/LuauRuntime.java) with application context. [FeatureHost](../core/src/main/java/io/github/raiven4ever/minnow/sdk/FeatureHost.java) serializes loads on a worker and only publishes a current generation on the main thread. Closing the activity invalidates pending results and stops observation.
2. [The JNI adapter](../native/runtime.cpp) accepts SDK and module source bytes. A fresh VM evaluates the SDK, exposes only the supported SDK import to the sandboxed feature, evaluates it and closes. The first response byte indicates success or error. The rest is UTF-8. The VM allocator has an 8 MiB budget and script execution has a 250 ms interrupt deadline per chunk. This is a guard against accidental loops. Only run trusted project code.
3. [FeatureBundle](../core/src/main/java/io/github/raiven4ever/minnow/sdk/FeatureBundle.java) validates the whole archive and [Overview](../core/src/main/java/io/github/raiven4ever/minnow/sdk/Overview.java) binds names to typed Java capabilities. Limits are 32 modules including the SDK, 64 KiB per source and 16 KiB per result. Text tokens must be nonblank single lines up to 512 UTF-16 code units. Change the typed constructor and Java decoder together when extending the format.
4. Compose reads a single immutable snapshot. The original settings metadata and default overview provide startup and failure fallbacks. No VM runs from recomposition, timers or individual taps. Java retains the existing chess, FSRS, database, sync and engine implementations. Windows keeps its own UI and consumes the same Java core.
5. [Gradle](../app/build.gradle) runs [luau_build.py](../tools/luau_build.py) before packaging. It verifies SHA-256 digests for upstream [Luau 0.751](https://github.com/luau-lang/luau/releases/tag/0.751) and its analyzer, caches them under `build/luau`, and uses NDK Clang for ARM64 and x86-64. Run online once before using Gradle offline. A clean of the root build directory removes that cache. Review the source and analyzer digests, bundled licenses and ABI checks together on upgrades.

Direct C++ integration uses the upstream compiler and VM with the NDK already used for Android engines. A Rust host would add Cargo and another binding dependency for this pilot. The standalone Lute runtime would duplicate services the host owns. Neither is needed here. The Java interpreter interface accepts bytes and is independent of Android so a future desktop host can reuse it.

See the [pilot measurements and recommendation](LUAU_PILOT.md).
