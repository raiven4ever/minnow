# Survival practice

## Choose a session

Home → Survive opens the practice menu. Use **From a game** or **From a position** to browse the corresponding Library tab. Survive on an item opens setup. Choose a color and a streak target. A custom target is a positive whole number, saved per game side or position. Return to Global to resume the configured Adaptive or Frozen rules. Custom attempts leave the adaptive window unchanged. Changing the human side on a saved board starts a fresh line. The FEN retains its original turn.

Random assigns the human side once per new attempt. The board faces you and the configured opponent automatically makes the first move when needed. Restart keeps your assignment. A game trains the selected player's turns, subject to the import filter.

Choose a phase to practice without a streak target.

| Mode | Start | Goal |
| --- | --- | --- |
| Opening | Standard starting position | Reach the middlegame |
| Middlegame | Eligible saved middlegame | Reach the endgame |
| Endgame | Eligible saved endgame | Win or draw |

Stockfish grades your move before a phase transition counts. Either player can cross a boundary. A game that ends early shows the actual chess result. A rejected move leaves the pre-move position available for review, **Analyze blunder**, and **Restart**. Your accepted move count is informational.

Back preserves unfinished phase attempts. Resume from Survive or the Survival queue. **Done** ends a phase run. **Play again** repeats the same exercise, while **Practice another** selects a new one. Loop queue continues after a short pause. Opening starts over with the configured opponent, whose move variety depends on the engine and its settings. Shuffle applies to the ordinary position queue. Phase selection uses its own history and weights. Removing an ordinary queue entry leaves its Library material intact.

## Managed collections

**Library → Collections** contains two permanent collections, Middlegames and Endgames. Open a collection to see provenance, White-relative evaluation, successes and misses. Unlock to add a playable FEN of the right phase or remove a position. Relock to protect it. Adding an automatic position manually protects it from retirement. Duplicate checks use piece placement, side to move, castling and en passant, excluding both move counters.

Open **Settings** and type part of a setting name, category, help text or keyword. Select a result to reveal and briefly highlight the control. Clear search to return to the list. Changes remain in the draft until you save. Each phase collection has its own values and **Restore defaults** action.

| Setting | Default | Effect |
| --- | --- | --- |
| Minimum population | 20 | Request background replenishment below this count |
| Maximum automatic population | 100 | Limit automatic admissions, excluding manual positions |
| Recently played positions excluded | 10 | Relax the exclusion when choices are scarce and avoid immediate repeats when possible |
| Successes before retirement | 3 | Retire generated or player-derived material |
| New positions per completion | 1 | Request fresh material after success |
| Maximum starting evaluation | 1.50 pawns | Bound the magnitude of the starting score |
| Starting advantage | Balanced | Filter relative to your assigned side |

Balanced means within half a pawn. Winning means more than half a pawn ahead, Losing more than half a pawn behind, and Any accepts either sign within the cap. If no match is available, try changing the filter, adding suitable material, or generating another game. Selection favors unseen, failed and less recently played positions. Lowering a maximum parks surplus automatic rows. Raising the limit makes them eligible again. Manual positions stay in the collection. Retired and removed rows retain their history.

## Material and resource use

Two equally rated Maia players at 1800 use stochastic replies with temperature 1. The first entry into each phase is eligible once per simulated game. A single game can supply both pools. Successful phase crossings during your own Survival games also become candidates. On demand, Minnow checks waiting positions from your play before simulating a game. Stockfish checks candidates with a 12,000-node search before admission. Terminal boards, unsuitable scores, missing evaluations and duplicate positions are skipped.

Background generation and **Only while charging** start enabled. The idle worker runs on Home while Minnow is visible, yielding between moves, and pauses for active play and analysis. It waits 350 ms between steps and rests for a minute after 480 steps. A simulated game stops after 240 plies at most. Opening an empty collection or requesting practice without an eligible position can run on demand even on battery. A request tries at most 12 games. Leave the screen to cancel. No service runs after you close Minnow.

## Recall

**Settings → Survival / Recall** starts with automatic enrollment and all three grades enabled. Inaccuracies, mistakes and blunders are independent switches. These choices do not change the Survival move filter, grading or failure rules. Disable automatic enrollment to require manual additions for future mistakes.

The queue stores the exact board before a graded human mistake, including side to move, castling, en passant and available move context. **Queued for Recall**, **Added to Recall** and a retry message report progress without a dialog. Patricia calculates solutions using the configured Recall profile. A canceled search stays queued. Failed searches retry after a delay when resources are available. Existing cards keep their answers, review dates and FSRS history.

**Add shown position to Recall** previews one board without a color picker. During blunder review this is the position before the rejected move. **Add game to Recall** accepts White, Black or Both and prepares each playable turn for the chosen sides. The original game move is not treated as the answer.

## Implementation

The shared strict Luau slices compose screens, search results, setup, navigation and playback. The settings catalog registers the controls and their searchable descriptions once. The shared Compose destination handles scrolling and highlighting. Android and Windows supply power status.

The Java SDK follows [Lichess scalachess Divider](https://github.com/lichess-org/scalachess/blob/master/core/src/main/scala/Divider.scala). GamePhase examines each ply. It counts knights, bishops, rooks and queens. At six or fewer the game is in the endgame. Otherwise the middlegame starts at ten or fewer, fewer than four friendly pieces on either home rank, or a mixedness score above 150. Mixedness sums the color and rank contributions of the 49 overlapping two-by-two regions. Once a phase starts the timeline cannot go backwards.

Schema 9 extends existing games with local setup fields and adds phase membership, selection history, saved phase runs, candidate work, pending enrollments and card context. The existing sync protocol continues to exchange Library games and positions, completed Recall cards and review history. Phase material, local preferences, overrides, context and outstanding work stay on the device. Enrollment and self-play share the serial database and engine worker. The idle scheduler cancels Patricia on interruption and checks generation ownership between moves and searches.
