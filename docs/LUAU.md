# Developing a shared Minnow feature

[main.luau](../luau/main.luau) is the entry point on Windows and Android. It selects a feature from the current page, installs back and keyboard actions, and asks the feature to compose the frame. Both hosts package the same workspace. Put new capability-specific modules together under [features](../luau/features) and import typed operations from [the SDK](../luau/sdk). Use strict mode throughout.

## Run the editor loop

From the repository root on Windows with the [build prerequisites](../README.md#development) installed, start the development app.

```powershell
.\desktop\gradlew.bat -p desktop run
```

The Gradle run task sets the workspace path. The desktop loader watches it automatically and checks for changes every half second. The installed distribution uses its packaged archive. Run `py -3 tools/luau_build.py` for strict analysis before handing off an edit.

For Android, install the debug build once on a development emulator with `.\gradlew.bat :app:installDebug`. Open the app and run `py -3 tools/luau_dev.py`, adding `--serial DEVICE` when multiple ADB targets are present. This watcher checks, bundles and transfers the same workspace into debug storage. Release apps omit the debug observer.

## Try a Luau-only change

A useful experiment is to let a player open the board editor directly from Play modes.

1. Open [play/modes.luau](../luau/features/play/modes.luau). Import the editor binding the same way [play/sources.luau](../luau/features/play/sources.luau) does.
2. Add a mode beside Custom Positions using the local mode helper. Give it the label “Set up position” and use the existing Set up callback from sources to start a fresh editor.
3. Save with Play modes open. Choose the new mode and verify that the board, Options and Use position actions work. Back follows the editor’s existing route to Custom Positions. Remove the experimental mode and import to restore the release layout.

This experiment reuses the SDK and both renderers. It requires no host build after launch. For a repeatable example, the Windows [reload integration test](../desktop/src/test/java/io/github/raiven4ever/minnow/desktop/ReloadTest.java) adds this shortcut to a temporary copy of Play modes and opens the editor through it. It also edits a temporary copy of Home, preserves an open settings panel, rejects a broken edit and recovers on the next save.

## Add a mode and change its policy

In the same modes file, copy the Standard menu block. Change its label and the first two arguments to Play.setup to "Black practice". Keep App.initialFen, change the side to "black" and turn off rated play with false. The first argument is the stable skill key. Use a new key for separate progress. The second argument is the display title.

After saving, choose Black practice. The match preview should say "The bot moves first." and offer "Start unrated game". The SDK supplies legal moves, the engine and persistence. Both platforms use the same menu block. The Windows reload test exercises this edit without shipping the additional mode. The Reduced Material slice shows another policy change point in its lowest function.

## Follow a frame

- Android starts the embedded Luau VM through MainActivity and the native bridge. Windows starts Lute with a private binary stream while Compose initializes. The first workspace takes ownership of that process. Each reload candidate has its own process. Only the transport differs. The archive loader resolves relative imports and the SDK alias within the workspace.
- The host forwards an event ID and value. The SDK invokes the registered Luau callback, reads the status after the action and again if launch or import handling changed it, and builds the next tree. Compose renders that tree and sends actions back. The Java SDK retains rule validation, scheduling, engine work, storage and platform access.
- Use App.remember for page-local drafts. Use App.persist for workspace state that should survive navigation. Keep the values serializable. Recreate handlers each frame. Reload transfers the data into a candidate runtime and retains the previous runtime if the candidate cannot render. Callbacks from retired runtimes are ignored.
- In [Library](../luau/features/library), Luau chooses the filter, display order, selection and actions. The SDK returns ordered identifiers and fetches complete records in a batch around the visible grid. Stable string IDs preserve database precision. Selecting, sharing or restoring items uses the relevant IDs across the full collection.
- Validate business rules in Java and cover them with SDK tests. Cover rendering, process integration and reload in the host. Keep automated tests outside the Luau workspace.

See [migration verification](../verification/README.md) for parity checks and [runtime benchmarking](../verification/BENCHMARK.md) for independent measurements on each platform.
