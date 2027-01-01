# Minnow design system

[Shared Compose renderers](../shared/io/github/raiven4ever/minnow/presentation) draw the same [Luau workspace](../luau/main.luau) on Android and Windows. Consult [user stories](user-stories.md) for the original workflows and [personal training](PERSONAL_TRAINING.md) for current Recall, Library and Survival behavior.

## Navigation and interaction

- Use [Home](../luau/features/home/view.luau) for action hierarchy. Reserve the filled green action for the next step. Use paired tonal buttons for equal alternatives. Keep Home’s common destinations visible and explain how to populate empty shortcuts.
- Follow [Play modes](../luau/features/play/modes.luau) for lists. Use a short heading, a clear action per row, muted supporting text and a chevron for navigation. Put related actions such as editing a configuration or collapsing a branch at the end of the same row. Give the action an accessible name including its subject.
- Keep Back at the start of the title row. It exits the innermost choice before leaving the workflow. Retain unsaved settings while visiting a nested form. Start a newly opened form at its heading. Use Done when it commits changes. Avoid a second button with the same effect as Back.
- Limit each screen to one scrolling container per pane. Keep destructive actions in the relevant management view and explain what survives deletion. Keep the action for selected items within reach even in long lists.
- Use [Library](../luau/features/library/catalog.luau) cards for local and linked games. Use the same board, text hierarchy, replay policy and view controls. Keep source management in Manage. Offer local copies, hiding and restoration on the linked game. Keep Trash separate from external sources. A search with no matches should offer to clear the filters. An empty collection should offer an appropriate next step.
- Use [Analysis](../luau/features/analysis/board.luau) for board layouts. Keep the board and controls side by side on Windows and in reading order on phones. Keep the turn, evaluation and position name secondary to the board. Retain the current perspective as the turn changes.
- Survival puts opponent, streak and status before the board. Grade, accuracy, recommendation, outcome and next actions follow. Preserve the original feedback when returning from Analysis.

## Components and measurements

Use the light Material 3 palette in `theme/Colors.kt` and the shared controls in `components/Components.kt`, `components/ReviewControls.kt` and `library/LibraryControls.kt`. Dimensions use dp, typography uses sp.

| Element | Current treatment |
| --- | --- |
| Surface and text | Paper `#F8F8F4`, ink `#20291F`, muted `#586457` |
| Screen | Use safe drawing insets. Keep the phone column within 560 dp. Center desktop Library grids within 880 dp and forms within 640 dp. Leave a 20 dp gutter for content. Use flexible gaps only between groups. |
| Heading, Title, Copy | Heading 32/38 Black, centered Title 24/30 Black, centered Copy 18 or 14 for supporting text. All have 20 horizontal padding. |
| Command | Full width with 20 side margins, minimum height 58 on phones, 46 on desktop, radius 10, label 18/24. Optional 24 Symbol with 8 gap. Primary white on green `#395F3B`, tonal green on `#E8EDE4`. |
| Feedback | Pair grade color with symbol and text. Preserve polite live announcements for status and accuracy. Keep the recommendation near the attempted move. |
| Fields | Use the same left edge as the heading’s content below the bar. Give pasted PGN and FEN text several lines. Keep blank fields neutral until the user begins entering data. |
| Options | Use segmented choices for short, mutually exclusive options. Give dropdowns a visible indicator and right-aligned value. Make the entire checkbox, switch or dropdown row interactive with a minimum 48 dp target. |
| Boards in grids | Adapt the number of columns to the space available. Small and Large use minimum cell widths of 108 and 164 dp with a 12 dp gap. List omits the board. Details places a thumbnail beside the title. |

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
