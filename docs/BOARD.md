# Minnow native board SDK

## Reference and baseline

The starting point is [v0.7.0](https://github.com/raiven4ever/minnow/tree/07a25bf9d6f78baab4e273409d3f17f871fa6ac6). The [performance report](../verification/RESULTS.md) records measured per-launch board p95 of 20.267 ms on Windows and 163.323 ms on the Android emulator. The Android run had nine complete pairs. Use a fresh comparison on the same machine for performance decisions. The existing reference images cover the desktop Home board and black-side Survival after e4 at two widths, the Android Library empty state and the surrounding routes. Capture Analysis initial, e2 selected and e4 played on Android as well. Preserve a8 = 0, h1 = 63, the inverted view, semantic labels and enabled controls, the 310 ms slide with capture fade, castle and en passant, recommendation arrows, promotion, menu sizing and 900 ms replay cadence.

### Inventory at the starting commit

| Producer | Previous path | Requirement |
|---|---|---|
| Home, Play, Survival, Analysis and its panels, Recall review, editor | UI.board, a single Workspace position selected by a feature string, ChessBoard | Full-size interactive or read-only surfaces. Keep Windows split layout and Android inline layout. |
| Match, line selection, material, results, editor destinations, Recall deck, history and progress, Library empty state, imports, item and sort | UI.preview, Layout expanded FEN, PreviewPieces | Static surfaces with caller orientation, size and support for editor drafts. |
| Home shortcuts and recent, game sources, Recall batch and history | UI.menu, Widgets, BoardPreview | Still icons at 56 or 62 dp. Preserve parent click handling. |
| Library details and grids | UI.card, Entry, BoardPreview or PreviewPieces | Independent playback for visible PGNs and still FENs. Retain selection, long press and scrolling. |
| Editor palette and menu symbols | PieceIcon | Share the same raster assets. An individual piece is not a board. |

### Capability targets

The [Chessground configuration](https://github.com/lichess-org/chessground/blob/master/src/config.ts), [operations](https://github.com/lichess-org/chessground/blob/master/src/api.ts), [annotations](https://github.com/lichess-org/chessground/blob/master/src/draw.ts) and [types](https://github.com/lichess-org/chessground/blob/master/src/types.ts) are design references. Use an independent native implementation. No web view, JavaScript runtime or upstream assets.

- Represent complete positions, orientation, side, selection, check, last move, destination hints, coordinates, palette and animation choices as data on each instance.
- Support tap, drag, drop, cancellation, snapping, ghost pieces, movable restrictions, preselection and queued moves or drops. Luau decides which actions to offer and when to apply queued input. Java validates chess moves including promotion and castling.
- Compose automatic and user markings above or below pieces. Support arrows, rings, highlighted squares, labels, piece stamps, brush colors, widths, scale, opacity and transient effects. Native primitives replace DOM and arbitrary SVG injection.
- Treat configuration changes and instance removal as the native equivalents of imperative redraw, resize, stop and disposal. Static previews must avoid gesture detectors, per-square semantics and replay or animation jobs. Cache common artwork across simultaneous instances.
- Verify independent state, orientation, square mapping, gesture handling, rendering fidelity, cancellation and replay. Exercise the same binding archive on both platforms.

## Composing a board

The public types and constructors live in [board.luau](../luau/sdk/board.luau). The host consumes the same frame on Android and Windows. Primary placement uses UI.board once per frame. UI.preview accepts additional instances and an optional size. The same Spec fits a menu or Library card. Use a stable ID per instance. Replacing the ID resets local animations, replay and gestures. Persist feature choices with App.remember. Never persist callback tickets or a serialized Spec across frames.

| Need | Interface and behavior |
|---|---|
| Position | Supply 64 row-major pieces with dots for empty squares or supply FEN. Pieces take priority. Board.pieces accepts an incomplete editor placement. Board.inspect requires legal FEN and returns side, check, placement and legal paths. Board.play accepts a UCI move including promotion and returns a fresh analysis or nil for an illegal move. Board.replace edits one square without chess validation. |
| Coordinates | Board.index maps algebraic names to 0 through 63, returning -1 on invalid input. Board.name reverses that mapping. bottom defaults to White and only affects display and hit testing. |
| Read only and playback | Board.still creates a FEN preview. Board.new with no callbacks omits gesture and accessible action targets. Static boards have no slide jobs by default. Supply a replay PGN and interval in ms to advance while focused and stationary. Pausing keeps the current frame. Leaving composition cancels work. The eight-entry raster cache shares piece images by dimensions, scale and palette. |
| Interaction | Board.interactive adapts existing two-tap sessions. Board.new takes separate onTap, onMove, onDraw, onDrop, onDelete and onCancel handlers. Drag uses system slop or dragDistance in dp. Restrict drags by movable color and optionally a destinations map keyed by decimal source index. With no map, callers can implement free editing. The feature handles tap policy. dropPiece arms placement, off-board deletion uses to = -1. Input includes the original and captured pieces, modifiers and hold duration. |
| Queues | Store Board.queue per instance. Assign pending from onMove or onDrop and show intent with a mark. Clear pending on cancellation or a change of game. Board.consume removes the request before calling the provided validation and execution functions. Use current legal paths for a premove and the caller's placement rules for a predrop. Queueing never changes the current position by itself. |
| Drawing | Use draw for touch drawing, Shift or secondary drag for mouse drawing, and snap for nearest queen or knight geometry. The feature stores, toggles or erases marks. Layers paint in order within the under and over planes. Built-ins include square, dot, ring, line, arrow, piece, label and explode. A new explosion token starts a 450 ms burst. text supplies a label or a piece letter. Arrows default to gold (#E5A000) at 80% opacity with a shaft spanning 24% of a square and use a single fill without an outline, as requested after the initial visual comparison. Brushes use ARGB colors, opacity from 0 to 1 and widths relative to a square. |
| Styling and movement | Configure tile, last move, check, legal and selection colors, piece colors, rim, size, edge or all-square coordinates and rank side. Set showLast or showTargets to hide highlights. Give a new placement and last path for a slide. Interactive boards default to 310 ms. Set slideMs to zero to skip motion. Java resolves promotion, en passant and both castle paths. Compose draws the transition and optional drag ghost. |

### Drawing on the current position

**Release lesson from v0.8.0.** I shipped the Move map demonstration in Analysis tools and left drawing unavailable on the ordinary boards. The SDK demonstration belonged in host tests. Keep examples out of release menus and the packaged workspace unless the owner explicitly requests a product feature. Check the interaction on the existing boards before publishing.

On Windows, right-drag or Shift-drag between squares. Right-click one square for a ring. On Android, hold a square until the highlight appears, then drag and release for an arrow or release in place for a ring. Repeat either gesture to erase that mark. A quick drag still moves a piece.

UI.board uses Board.withDrawing on every primary board. Each board ID owns its marks. Selection and evaluation refreshes preserve them. A changed placement clears them. A supplied onDraw handler overrides this policy. Static previews, menu icons and Library cards keep their parent interactions.

### Per-arrow customization

Place an arrow mark in an over layer. Set its from and to fields to 62 and 45 for g1 to f3. Set the mark's brush.color to 0xFF2563EB for opaque blue. A second arrow can use a different brush or omit it for gold. The first byte is alpha. brush.width controls half the shaft width as a fraction of one square. To recolor a session recommendation, omit position.arrow from the displayed snapshot and supply the path as a mark. This leaves the underlying session intact. The Windows render test samples a blue mark and the default gold arrow on the same flipped board.

### Measured board response

[Individual selection timings and artifact hashes](../verification/board-latency.json) cover ten complete pairs per host. Each observation is the 95th percentile of twenty alternating e2 and d2 selections in Analysis, measured through visible paint. The table shows means of the ten launch percentiles and a paired bootstrap interval for the candidate minus reference. Both builds used the same data within each pair.

| Platform | v0.7.0 | Board SDK | 95% interval for difference | Assessment |
|---|---:|---:|---:|---|
| Windows | 20.39 ms | 21.61 ms | −0.42 to +4.24 ms | Inconclusive |
| Android API 37 emulator | 140.40 ms | 143.38 ms | −0.97 to +7.89 ms | Inconclusive |

Neither interval rules out a slowdown. The Windows median changed from 20.40 to 20.00 ms, with a 35.09 ms launch in the candidate sample. The Android median changed from 140.49 to 141.36 ms. The Windows capture included Java, Lute and conhost. Android reported the app process only. Earlier attempts hit a sleeping display, lost focus or disconnected before device setup. The first Windows run with eight complete pairs averaged 20.38 and 21.33 ms. The table uses the subsequent full run, including the slow observation. Windows ran the gold renderer. Android ran the preceding red renderer. The measured position has no arrows. These results describe square selection on this hardware and do not establish animation frame rates or physical-phone latency.

### Reproducing verification

- Run both Gradle builds and py -3 tools/verify_migration.py. The fast variant checks the reviewed production digest, language boundaries and single renderer. Run py -3 tools/test_verification.py for the negative fixtures.
- With the debug APK built, run py -3 tools/board_device.py build/board-check --drag in a new output folder. This uses the disposable API 37 emulator. The three fingerprint pairs in verification/board-v070.json came from the unmodified v0.7.0 debug build on that AVD. They cover decoded board ARGB bytes and canonical JSON of all 64 accessibility descriptions, bounds and selected flags per state. The engine ticker outside the board is excluded. The drag run also tests e7 to e5, drawing and erasing an arrow and ring without leaving Analysis.
- Run py -3 tools/board_benchmark.py with an unobstructed Windows desktop and the benchmark prerequisites in [BENCHMARK.md](../verification/BENCHMARK.md). The default is ten alternating pairs per platform with twenty square selections per launch on isolated copies of the same 1,000-game database. Use --platform windows or --platform android for one host. Inspect build/board-runs under the printed evidence folder. Exit status covers data collection. The independent paired intervals and status in board.json describe performance. Missing data or fewer than ten pairs remain inconclusive. The archived reference is pinned to v0.7.0. The v0.6.0 migration reference stays separate.
