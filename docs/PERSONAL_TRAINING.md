# Personal training

## Recall

Open Recall to review everything or select Opening, Middlegame, Endgame or Games. Create subdecks at any level. A parent includes descendants in its counts. Choose Review deck for direct members or Review with subdecks for the whole branch. Browse cards to select multiple positions and move them. Moving a deck under itself or a descendant is blocked. Deleting a deck promotes its children and retains its cards in its parent or Unfiled.

The shared [deck slice](../luau/features/recall/decks.luau) owns the hierarchy, moves, destinations and membership overrides. It follows the tree and reparenting behavior studied in Anki’s [tree](https://github.com/ankitects/anki/blob/fd8bcb46cefe2f8178b28b181c06e73e36d994ec/rslib/src/decks/tree.rs) and [reparenting](https://github.com/ankitects/anki/blob/fd8bcb46cefe2f8178b28b181c06e73e36d994ec/rslib/src/decks/reparent.rs) code. Minnow retains cards on deletion. Its implementation uses typed Luau and the existing Minnow scheduler. The SDK stores structured values, returns card metadata in batches and schedules the supplied IDs against shared daily limits.

Add a position from the board or Library. A suggested deck follows the position’s phase. For a game, select White, Black or Both. The default destination is a subdeck under Games named for that game. Choose a different deck or create one before saving. Repeated positions keep their existing membership and schedule. Settings → Survival → Recall controls automatic enrollment separately from the Survival move filter.

Settings → Recall → Engine selects a shared configuration. Stockfish is the default. Review accepts exactly one move from the selected engine. You can move while the search runs. A failed search offers a retry and leaves the schedule unchanged. The active card has priority over two predicted successors. A temporary cache keys each answer by card, review version, board and engine configuration. Leaving review cancels obsolete searches.

## Survival

Opening offers the standard start or a named starting line. Search by ECO, name or moves, open a preview and pin favorites. The [versioned offline source](../core/openings/README.md) feeds the Gradle openingIndex task. The build replays each line and advances the irreversible phase detector after each ply. Identification walks back from the displayed board to the most recent named position, including transpositions. Only the dedicated Opening picker requires an Opening result. The full index remains available for identification and generation.

Settings → Survival → Middlegame or Endgame → Configuration sets defaults independently. Changes made while starting a practice session apply to that session. Generated practice starts with two Maia profiles at 1800 and temperature 1. Select separate shared profiles for White and Black. The exercise opponent remains independent. Standard, FEN, a selected PGN ply and a named opening are available. Remember last falls back to the specific default, then the standard board. Explicit positions must be playable and cannot have passed the target phase.

Generated material is matched against the starting line and both engine profiles. Automatic generation yields between moves and respects power preferences. Managed pools default to 20–100 positions, ten recent exclusions, retirement after three wins and one replacement per success. The default score limit is 1.50 pawns. Balanced means within half a pawn. Manual material is protected from automatic retirement.

From games uses Library or a linked source. Latest prioritizes recorded game dates. Random samples uniformly. Weighted halves the relative weight every 20 games by default. The last ten practiced games are held back by default and reintroduced oldest first if needed. Original requires an identified player. Phase transition takes the first playable board in the phase. Move classification selects the board before a qualifying move by the chosen player. Its filter can inherit Survival or be set independently. Neither strategy applies the generated score cap. The configured opponent takes over when it is their turn. Loop continues practice until Done.

## Library

Under Collections, create a normal collection or link a read-only source. Choose a directory and optionally include descendants, enter a public GitHub repository URL with optional branch and folder, or enter any public Chess.com or Lichess username. No credentials are used. The username does not identify the local player. A link has its own local name. Use Settings → Library → Linked collections to manage refresh frequency, cached games and links.

Directory refresh compares file versions. GitHub resolves a revision and compares blob IDs. Chess.com retrieves monthly archives using conditional requests. Lichess pages backward through completed games, overlaps the latest day on incremental refresh and reconciles full history weekly. The default refresh interval is 24 hours. A single network worker reads sources. Parsing happens off the UI thread. Writes are staged in batches of 64 before a transaction replaces the visible snapshot. A failed or interrupted refresh leaves the previous snapshot available. Browsing transfers 24 rows plus a continuation check. File and HTTP response reads are bounded. Split PGN files larger than 32 MB.

Hide a game to exclude it from normal browsing and practice. Restore it through the hidden view. Make a copy to edit it independently. Unlinking removes the local cache and never writes to the source. Training material retained separately stays available.

Settings → Library → My identities matches PGN Site, Event or both. Separate aliases with semicolons. Domain rules match host boundaries. Ambiguity leaves the choice open. An explicit choice on import takes precedence over later detection. Personal result and color filters use the configured rules for existing games.

## Data compatibility

Schema 10 preserves the existing card IDs, grade history, FSRS state, Library rows, engines and Survival queues. Pending enrollments become cards without engine work. The legacy answer column remains empty for wire compatibility. New reviews require a live engine. Both devices should run the current version for live review. Synced cards without a local destination are available under Unfiled. Deck organization, pins, identity rules, linked caches and phase configuration are local. Phase runs retain the initial board and move history when available. Older rows can resume from their stored FEN.

## Verification

Run `py -3 tools/luau_build.py`, `py -3 tools/verify_migration.py --fast`, `.\gradlew.bat build :app:assembleDebugAndroidTest` and `.\desktop\gradlew.bat -p desktop build installDist` from the repository root.

| Area | Regression coverage |
| --- | --- |
| Decks, card moves, pins, settings and navigation | Windows `ReloadTest` drives the shared workspace and reopens saved state. |
| Upgrades, scheduling and sync | `CollectionCheck` exercises the previous schema, enrollment and restricted queues. `SyncTest` covers device exchange. |
| Live review | `ReviewSearchTest` controls search completion and cancellation. `LiveReviewCheck` submits moves against Stockfish on both hosts. |
| Openings and practice | `OpeningsTest` replays the catalog. `GameOrderTest`, `DerivedCheck`, `PhaseCheck` and `PhaseEngineCheck` cover sampling, extraction, phase defaults, engine turns and background work. |
| Sources and identities | `DirectoryTest` uses temporary files. `PublicGamesTest` uses deterministic provider responses. `PlayerIdentityTest` covers matching and conflicts. |

Run Android `SettingsInstrumentation` on a disposable emulator with the x86_64 debug and instrumentation APKs. Run Windows `EngineSmoke` with the test classes and installed distribution libraries on the classpath and the engine directory as its argument. Both invoke the shared host checks. Keep test profiles separate from personal data.

The full `tools/verify_migration.py` also compares against frozen v0.6.0 images. Inspect differences in the captured screens under `build/verification` alongside the navigation trace. The reference predates deck management and linked collections.
