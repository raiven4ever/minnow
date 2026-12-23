# Minnow Android design system

This baseline describes the current [Compose UI](../app/src/main/kotlin/io/github/raiven4ever/minnow/ui). Read the relevant story in `docs/user-stories.md` for intended changes. Update this guide when approved work introduces a reusable pattern.

## Navigation and interaction

- `MainActivity.kt` hosts a single edge-to-edge activity. `ui/MinnowScreen.kt` dispatches published Java states. Compose owns transient presentation state and forwards actions. Back dismisses nested choices before leaving the current flow.
- `home/HomeScreen.kt` puts Library in the title row. Play Standard or Resume game is primary. Play modes and Analysis share the next row. Survive and Recall show live counts, followed by favorites or manual pins. Import game or position opens the library importer. Shared PGNs still use `importing/ImportScreens.kt` for player identification and training.
- [Library](../app/src/main/kotlin/io/github/raiven4ever/minnow/ui/library) separates Games, Positions and Collections. Use a bounded lazy grid with one scroll owner. Sort & view previews a list, detailed rows or three- and two-column boards before applying changes. Retain order and layout per collection during navigation. Keep selection separate from opening an item. Distinguish removing a membership from moving an item and its history to Trash.
- Library import accepts pasted text or a file, previews the starting board and offers a name and destination. A matching item prompts for reuse, keeping both or skipping. A saved item offers Analyze and Survive. Only a game needs a player side for Survival.
- `survival/SurvivalScreen.kt` puts opponent, streak and live status above the board. Grade, accuracy, recommendation, outcome and the applicable next action appear below it. Use explicit retry actions for engine failures. Stack Add shown position to Recall, Analyze blunder and primary Restart below the recommendation. Back from this analysis returns to the original feedback.
- [Analysis](../app/src/main/kotlin/io/github/raiven4ever/minnow/ui/analysis/StudyScreen.kt) places evaluation above the board and notation and history controls below. Keep viewing orientation fixed across turn changes. Restore returns to the prior line. Both colors start manual. Stage responder choices by color and apply them together.

## Components and measurements

Use the light Material 3 palette in `theme/Colors.kt` and the shared controls in `components/Components.kt`, `components/ReviewControls.kt` and `library/LibraryControls.kt`. Dimensions use dp, typography uses sp.

| Element | Current treatment |
| --- | --- |
| Surface and text | Paper `#F8F8F4`, ink `#20291F`, muted `#586457` |
| Screen | Safe drawing insets, centered scrollable column up to 560 wide, 12 vertical padding and spacing. Use `Space` for flexible gaps. |
| Heading, Title, Copy | Heading 32/38 Black, centered Title 24/30 Black, centered Copy 18 or 14 for supporting text. All have 20 horizontal padding. |
| Command | Full width with 20 side margins, minimum height 58, radius 10, label 18/24. Optional 24 Symbol with 8 gap. Primary white on green `#395F3B`, tonal green on `#E8EDE4`. |
| Feedback | Pair grade color with symbol and text. Preserve polite live announcements for status and accuracy. Use the grade mapping in `SurvivalScreen.kt`. |

## Chessboard and assets

Reuse `board/ChessBoard.kt`. The square Survival board fills available width up to 520 and the safe viewport height. Alternate `#EDF0D8` and `#83A66B` squares, with outlined pieces scaled to 86% of a square. Keep orientation independent of the active turn. Preserve tap selection, legal targets, last-move highlights, recommendation arrow and stable screen-reader labels for all 64 squares during slides.

Analysis and Survival share the interactive board and four-choice promotion dialog. Use `BoardPreview` for still FENs and `PreviewPieces` for recorded game frames. Only visible games replay by default. Pause playback during scrolling, selection and backgrounding. In selected-only mode a tap on the thumbnail selects a preview and the title opens the item.

Use the shipped [Material Symbols Sharp](../app/src/main/assets/symbols) and retain [credits](../app/src/main/assets/CREDITS.txt). The [Kaneo prototype](design/prototype/README.md) is historical. Local `docs/design/mockups/` shows earlier 390 × 844 layouts. The app uses Material typography with explicit size and weight overrides. Gotham appears only in mockup guidance.

## Editable design handoff

Use the local `stories/REVIEW.html` as the visual authority. `stories/design/FLOWS.md` maps the approved journeys to stories. `stories/FIDELITY.html` pairs the SVGs with Android captures. Recall shows Patricia preparation and retry only during explicit card creation. The study screen reveals the saved best move immediately after an answer.

1. Start with the story's entry points, actions, transitions, Back behavior and recovery. Review evidence by interaction problem. Local `docs/design/references.md` contains placement references from promotional images only.
2. Save editable SVGs in the story's design folder. Use a labeled viewport, named groups, live text, reusable vector elements and realistic content. At 390 wide a standard command spans 350. Show system insets and scrolling boundaries.
3. Group related states for approval. Include empty, loading, failure, exceptional and disabled cases where applicable. Identify reusable components and any proposed departures. Link the exact approved revision to the specification.
4. Compare actual device captures with the approved states. Check smaller displays, larger text, touch targets, contrast, screen-reader order and restoration. Label any untested behavior explicitly.

## Game and review controls

Home offers immediate Standard play or the paused match, plus the mode list. Shortcuts show favorites by default. Pinning filters the same items. Use the same board and seat throughout a match or puzzle. Keep the side to move visible independently of orientation. The board editor allows incomplete setups and validates on use.

Match previews show the setup, player color, first mover, skill rating, placement progress, bot and eligibility. Reduced material bars share the same scale across all 15 choices. In Analysis, Done commits staged engine settings. The direct Replies screen applies a responder to the current line. Reveal Recall answers only after a move or Give up. Correct moves require a grade and misses record Again automatically.
