# Semantic ownership review

Reviewed production SHA-256 68f63d6663fc0debd06acb578241c143eb6c5185d52302bdbb03c2cea5447341

The digest covers production sources in the verification roots. Review changed responsibilities before replacing it. A passing source scan alone cannot tell whether a new SDK method hides a workflow. Trace from user input through the binding to the resulting state, including cancellation and asynchronous completion.

## Luau

[main.luau](../luau/main.luau) selects views and registers actions. [Navigation](../luau/features/navigation.luau) prioritizes saved attempts over incoming documents, chooses the side for recognized imports, routes domain events and decides whether leaving Library resumes analysis, restores an attempt or goes Home. Home registers the refresh callback for sync. The play slice assigns the skill key, color, rating preference and starting position. Reduced Material chooses the lowest rating, breaks ties by piece count and randomizes remaining ties. These decisions can change without changing the host.

The SDK modules translate typed operations into the binary protocol. The only direct stream access is in the Lute bootstrap. Its native module imports supply the compiler and standard streams. Workspace modules run through the archive resolver. Review future changes to the bootstrap separately from ordinary feature imports.

## Java

The session package retains state for chess positions, engine jobs, paused attempts, analysis timelines, storage and synchronization. Bindings expose domain data and events. For example, PlaySetup parses or accepts an initial board, finds an eligible opponent and validates rating eligibility. Ranking.sampleMinimum accepts numeric scores with no knowledge of materials or ratings. The feature supplies the two criteria in order and explains ties. The Windows host test opens the initially tied combinations and verifies the lowest piece count and explanation. The selection of a specific mode and its menu entry are in the play slice. Library supplies ordered IDs and batch reads. Decimal IDs cross the grid boundary as a delimited string, preserving 64-bit values. Kotlin reports the visible range. Luau requests an initial 16 records, then adjusts for viewport size and scroll position. Play-only preparation skips bookmark reads and preserves loaded links until a catalog refresh. Session snapshots contain resource facts and a source item ID. There is no return-screen callback in StudyController.

Review the controller boundary particularly closely. Java still publishes loading, failure and domain records and has release-era names such as Home and Screen. Changing their contents, the rules that validate a move or the scheduling algorithm requires SDK tests. Adding a destination, deciding a tie policy or assembling a screen belongs in Luau. Check that future domain events describe what happened without naming a destination.

## Kotlin

Shared Compose code renders the supplied node hierarchy, chessboard, controls, animations and dialogs. Layout and board data come from the frame. The promotion picker maps native input to piece indices. Platform hosts forward back, file, window and sync events. A page key resets Compose state. Neither host compares that key to a destination to choose a workflow.

## C++

The native bridge loads the runtime and archive, registers the invocation boundary, applies execution limits and returns encoded results and errors through JNI. It has no storage, chess or rendering implementation. The Windows Lute process uses the same encoded calls. The Java launcher starts one transport alongside window initialization. Only Workspace hands it a module bundle. A reload gets a fresh process, and closing the launcher retires any unused pending child. Both reload tests use this factory.

## Python

Build scripts package and analyze the workspace. Verification checks source boundaries and artifact contents, runs the release cases and compares the trace and rendered images. The benchmark runner builds isolated copies and records observations. Neither distribution requires a Python interpreter at runtime.

## Cross-platform

Both hosts consume the same main module, typed bindings, Java core and Compose renderer. MainActivity handles Android lifecycle, intents and permissions. The desktop window handles file drops, keyboard events and the development watcher. The reload integration test composes an editor shortcut and an unrated game as Black in a temporary copy. The example changes only Luau workspace content. See [the development guide](../docs/LUAU.md).

This review concerns responsibility allocation. The separate parity check covers only the routes and image sizes listed in [the verification guide](README.md). It cannot establish exhaustive parity for every possible game, saved database or interaction.

## Native board review

Traced all four placements (primary pane, inline, menu, Library card) to Node.Board. Only ChessBoard.kt draws board squares and piece sprites. The same fill-only arrow path (default #E5A000) draws recommendations, gesture previews and annotations. The host artwork adapters rasterize individual assets. Native pointer handling resolves a square and reports input through registered events. Each composition owns its gesture, playback and motion. The bounded shared atlas only holds images.

The Java Workspace now transports an opaque frame. It no longer chooses a position by a feature name. BoardApi supplies domain snapshots, legal moves and placement editing. BoardGeometry and BoardMotion calculate coordinates and move paths, including the rook in Fischer Random. Luau chooses session actions, editable tools, side, orientation, replay, annotations and their lifetime. The shared Luau board adapter toggles a separate annotation layer for each primary board. Native input distinguishes secondary clicks and touch holds from regular moves. The renderer applies the default 80% opacity to gold arrows and preserves custom brushes. No changes to the interpreter or platform service boundary.

## Settings and engine review

Home and Play modes open the same Luau Settings page. Its draft owns pending role assignments, filters and the window selection. Back returns to the originating page. The shared picker also runs inside Analysis and game setup. Its editor saves a configuration separately from assigning a role. Duplicating clears the identity and keeps the parameters. Only the SDK issues a fresh identity on creation.

Traced Settings through SettingsApi to GameSettings, Survival attempts through LibraryTraining and Store, and selectors through BotApi and Bots to the engine workers. Luau collects the Frozen streak directly. GameSettings resolves it for both standalone and Library attempts and converts legacy window values to equivalent streaks. Adaptive retains its saved target and calculation. The SDK validates numbers, role compatibility and references, restores legacy rows, protects calibrated games and calculates streak targets. Analysis resolves shared identities before refreshing the search. Existing Recall answers remain immutable. Both hosts provide version metadata and storage. Windows resolves its profile separately from installed files. Its installer moves the existing database and preferences before removing old packages. No platform-specific Settings view, engine editor or sample route is included.

## Survival queue review

Shared Luau defines the Home and board links, queue rows, playback settings, replay prompt, timed advance and Done action. The Java SDK handles eligibility, side selection, random ordering, resume, transactional replay and local storage. The host tests exercise those operations with SQLite. Both platforms render the same workspace without platform-specific playback screens.

## Phase practice and Recall review

The shared Survival slice defines the five mode choices, Library setup, managed collection actions, session objectives, review actions, and replay timing. Replay requires both the SDK completion phase and a resolved queue count. An empty queue alone cannot end a live turn. The shared Settings catalog associates each control with its category, search terms, description and renderer. Luau owns draft edits and destination selection. The Compose destination node performs scrolling and temporary highlighting.

Traced setup and restoration through ExerciseSetup, SurvivalQueue, PhaseSessions and Survival. Java owns validation, side assignment, chess rules and persistent state. GamePhase computes boundaries. PhaseSelection and PoolRules implement admission and selection policy. SelfPlay and TrainingIdle coordinate engines and limit resource use. Mistakes records pre-move positions independently from the Survival grade filter. Enrollment and DeckStore preserve existing cards and schedules. Schema 9 adds local data alongside the existing sync fields.

The host power adapters use Android BatteryManager and Windows GetSystemPowerStatus. Both hosts use shared SDK and workspace modules. Reviewed the shipping routes and module names for demos. The controller, SQLite, engine and reload fixtures live under host or test sources.

## Personalized training review

Traced Recall from the shared landing screen through manage and decks. The tree, names, collapse state, enrollment choices, membership overrides and descendant traversal live under luau/features/recall. Java accepts opaque destinations and card IDs. RecallQueue applies scheduling limits. ReviewSearch owns process lifetime and request validation. Submitted moves wait for the active search, and DeckStore checks the grade version inside a transaction. Enrollment inserts positions without invoking engines. RecentMoves formats bounded move context for enrollment and analysis. No legacy answer lookup remains in the shipping review path.

Traced the shared opening picker through catalog paging, name-based pins and selection. The build compiles the vendored opening data and the chess package indexes normalized positions. The same board snapshot binding provides identification on both hosts. Middlegame and Endgame use one configuration view. The workspace selects collection, source, profile IDs, filters and starting line and saves the successful session. The SDK validates complete positions, extracts playable plies, orders games and coordinates self-play.

Traced Library actions through identities, imports, linked browsing and scoped training. Luau manages preferences, manual import choices and controls. The practice form loads the collection catalog asynchronously when selecting From games. Java matches headers and provides paged reads, versioned provider retrieval, staged SQLite updates and cancellation. Directory access uses a read-only Android document tree or a Windows directory selected by the host. No provider login or write path was added. Android and Windows share the feature modules and SDK storage. The new engine, provider, migration and reload fixtures are in test sources.

## Shared library cards and controls

Trash places Restore all above the scrolling grid and passes the existing entry IDs to Library.restore. The Library slice owns filtering, selection, preview and navigation. Both browsers use catalog.luau. The linked browser supplies the first row ID as the grid page key. The SDK resets the visible range and Compose scroll state together when that key changes. Page selection stays in the linked browser. The successful remove callback closes the linked detail. Error responses leave it in place. Tapping a linked card opens its source detail, while ordinary cards open Library detail or toggle selection. LinkedLibrary returns the position, PGN and move count with the existing page. No per-card request or new workflow binding is required. Hide and restore use the existing SDK operations. Closing management returns to the browser without changing the source file.

Luau supplies disclosure labels, form options and confirmation actions. Shared Compose controls render them and forward events. Dismissing a confirmation bypasses its destructive action. Platform hosts contain no new feature routes. VisualSeed and VisualAudit are desktop test sources only.
