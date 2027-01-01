# Analysis and Game Review research

## Evidence and boundaries

The starting build is v0.12.2 (87693ef). These are behavioral references. Minnow uses original Java, strict Luau and shared Compose implementations. No upstream code, calibration weights, artwork or screenshots are bundled. Network services such as Lichess cloud evaluations, correspondence forecasts, collaborative study rooms, tablebase queries and user accounts cannot be dependencies of an offline workspace.

| Source, revision and license | Interaction or implementation studied | Consequence for Minnow |
| --- | --- | --- |
| [Lichess web controller](https://github.com/lichess-org/lila/blob/f95fcb7071fad7bdbce5ceb91bed93617d423d72/ui/analyse/src/ctrl.ts), [navigation](https://github.com/lichess-org/lila/blob/f95fcb7071fad7bdbce5ceb91bed93617d423d72/ui/analyse/src/navigate.ts), AGPL-3.0 | A path identifies the cursor. Jump resets pending promotion, threat view and computer evaluation. Next resolves a fork. Branch navigation skips forced sequences. Promote changes sibling order. Delete removes descendants. PGN import/export, explorer, local engine, shapes, practice and retrospective review are separate concerns. | Keep move identity distinct from board identity. A repetition, transposition and return to an existing branch require different handling. Navigation must invalidate delayed bot replies. |
| [Lichess mobile](https://github.com/lichess-org/mobile/blob/eb8ff7ffd1907219973f9d62310a8a12789eda9a/lib/src/model/analysis/analysis_controller.dart), GPL-3.0 | The current path, node opening and immutable tree view are separated. A jump expands hidden children. Promotion can be local or through all ancestors. Deletion returns to the parent. Share can include variations. | Keep tree edits independent of a saved source. Refresh presentation only when the underlying data changes. Board orientation is independent of side to move. |
| [WhatsThisPosition classifier](https://github.com/acunli/whatsthisposition/blob/7b35e19f069671bab5d5576ea6cd877b555c09aa/src/lib/review/classify.ts), [explanation facts](https://github.com/acunli/whatsthisposition/blob/7b35e19f069671bab5d5576ea6cd877b555c09aa/src/lib/facts/explain.ts), GPL-3.0 | Mover-relative comparisons, second line, previous error, declined sacrifices, hanging material and PV material swing. Separate static facts from possible continuations. | Validate every PV against the board. Indicate conditional outcomes explicitly. Do not call a simple exchange a sacrifice or an unverified line forced. |
| [Chess-Review](https://github.com/T-Julsgaard/Chess-Review/blob/0dce4d08dd90d84929ea50fa96e79357a128bdb9/lib/calibrated-review.js), GPL-3.0 | Checks search protocol, legal choice count and completeness by color. Separates played score from best score. Excerpts and incomplete runs have different evidence from a complete game. | Distinguish progress, missing scores and forced moves from decisions. Keep engine identity and search settings with the evidence. |

## Interface references

[Desktop Analysis](https://www.chess.com/analysis), [official annotated screenshots](https://www.chess.com/news/view/game-review-design-update), [Game Review](https://support.chess.com/en/articles/8584089-how-does-game-review-work), [mobile screenshots](https://www.chess.com/news/view/chesscom-releases-new-mobile-game-review), [mobile Review](https://support.chess.com/en/articles/10328363-how-do-i-use-game-review-on-the-app) and [mobile Analysis](https://support.chess.com/en/articles/10473022-how-do-i-use-game-analysis-on-the-app) were used as references. The standalone game-review URL was unavailable through the research client. Official screen captures show the reviewed experience without requiring a private account.

- Desktop places a large board on the left. The right column keeps a compact evaluation and principal variation near the top, clickable paired move rows in the middle and playback controls below. Opening information, board suggestions and line insertion are accessible without leaving the position.
- The review overview pairs the game graph with two accuracy scores and matching classification counts. During review the coach, evaluation and highlighted move precede the score sheet. Best, Retry and Next are adjacent. The graph tracks the selected move. The board shows a destination badge and alternative arrows.
- Mobile stacks the board, selected move, coach and reachable navigation. A compact score sheet and graph share the remaining space. A retry updates the feedback in place. Preserve Minnow's light surfaces, typography, board and green actions. Primary explanations must always appear on selection. Continuation playback is supplementary.
- Check long names, black-to-move FENs, mate scores, single legal replies, underpromotion, en passant, castling, nested variations, duplicated positions, changing engine while searching, cancellation, tiny windows and large fonts.

## Published guidance and limits

[Chess.com classification criteria](https://support.chess.com/en/articles/8572705-how-are-moves-classified-what-is-a-blunder-or-brilliant-etc) use rating-sensitive expected points. The published loss boundaries are 0, .02, .05, .10 and .20. Best has zero loss. Increasing losses yield Excellent, Good, Inaccuracy, Mistake and Blunder. Exact boundary ties, model coefficients and special-label precedence require explicit local choices.

Great rewards a critical resource or only good move. Brilliant requires a sound sacrifice without a bad outcome or an already overwhelming alternative. Tricky is an unusual sacrifice or threat in the Good or Inaccuracy bands, excluding ordinary recaptures, retreats and threats shared with the best move. Miss concerns failure to exploit an opponent's error. Book needs opening evidence. Forced needs a single legal move. Chess.com's private ratings model, rarity data, book and accuracy formula are unavailable. Local estimates must be identified as such. Aggregate accuracy from a public game cannot establish agreement on individual labels.

## Training isolation

The pre-change Survival fixture records 120 outcomes from v0.12.2 across colors, centipawn boundaries, mates, frozen, adaptive and custom training. Its test compares exact floating-point accuracy, acceptance, streak, target, window, recommendation, outcome, board and subsequent reply or restart. Coaching must consume evidence after the existing training decision. Recall scheduling, review grades, exercise selection and persistence remain independent.

## Offline comparison

The desktop and mobile articles linked above expose three identifiable moves in two board positions. The second mobile choice is the suggested retry from the same position. This is a diagnostic sample, not a full-game agreement estimate. No private reviews or remote engine calls are used. Reproduce with the SDK test class `review.ReviewCalibration`, passing a local Stockfish 19 executable and depth 16. It uses two variations and the same score conversion as the app.

| Published example | Reference | Local | Estimated expected score lost |
|---|---|---|---|
| Desktop 26...Rc2 | Blunder | Blunder | 36.79% |
| Mobile 25.Rf1 | Mistake | Inaccuracy | 8.32% |
| Mobile retry 25.Nd6 | Best | Best | 0% |

Agreement was 2/3. Replacing the two local Rf1 evaluations (−0.41, −1.34) with the displayed pair (−0.51, −1.68) gives a 10.31 percentage point drop at the fallback rating of 1500, crossing the published 10% Mistake boundary. This explains how the classification can differ for this pair. It does not establish Chess.com’s internal scores, rating curve or search settings. Keep the public boundary and test it explicitly instead of tuning it to a single position. More annotated games are needed to estimate per-label agreement.

## Interaction and verification record

The two hosts load the same Analysis and Game Review screens. The Java SDK owns positions, engine work, evaluation, the variation tree and PGN. Luau selects modes, controls retry and playback, and builds the visible score sheet. The shared Compose timeline renders the graph and converts taps to move indices. No example games or reference images are packaged.

| Interaction | Minnow behavior and evidence |
|---|---|
| Navigate and edit | First, previous, play, next and last follow the selected line. Desktop arrows step through moves or a continuation. Up and down jump to the ends. The move list groups side lines with collapse and expand. Previous and next fork, promote, make main and delete are in Tools. VariationTest covers a nested game, sibling preservation, promotion, deletion and restoration. |
| Import and share | Paste a FEN, tagged PGN or bare moves under Tools. Select a line for export, optionally retaining siblings. The original Library game is unchanged. Node notes, NAGs and colored PGN arrows and circles survive export. VariationTest includes Black to move, bad branches and drawings. |
| Explore | Explore openings lists legal moves that reach named positions in the bundled index. The current opening looks back for the most recent named position. There are no online popularity numbers. Threats analyzes a hypothetical turn pass, clears en passant and refuses to pass from check. Keyboard navigation, board taps, new searches and leaving the view invalidate pending work. |
| Engine | Tools selects one to five visible variations. At least two are requested when legal for runner-up comparison. PrincipalLinesTest exercises partial depths, bounds, cancellation and malformed lines. Select Add to insert a continuation. A non-evaluator analyst remains a move suggestion. Review uses the configured Stockfish evaluation profile in that case. |
| Coaching | The overview has a full-game graph, per-side accuracies, critical positions and counts. Select a move for its label, coach, board and evaluation. Best and Line play through legal continuations. Retry compares the exact move including promotion. CoachTest covers all 12 labels, threshold boundaries, ratings, castling, promotion, en passant, checks, mate, hanging material, attack geometry, pins, forks, skewers and discovered check. Synthetic engine scores test decisions separately from empirical calibration. |
| Training | Survival receives observations only after its own grade. TrainingCoachTest checks search count and malformed PV handling. SurvivalParityTest compares the pre-change fixture. Recall retains its configured answer and grades. A correct full-strength answer can show Best, Book or Forced. A different answer gets a board explanation and can be analyzed after the grade is recorded. Completed matches enter review from their saved moves. |

### Graph

The plotted value is a fixed estimate of White’s chances, 1 / (1 + exp(−0.00368208 × White centipawns)). A mating score maps to the appropriate endpoint. This scale is independent of the player rating adjustment in classification. EvaluationCurve computes the control points of cubic Bézier segments using the harmonic mean of consecutive slopes. Flat tangents at reversals preserve local peaks. Separate paths leave unreviewed gaps empty. Compose draws the SVG-equivalent cubic commands directly with Path.cubicTo, with no generated XML or web view. EvaluationCurveTest checks both colors, extreme values, adjacent controls and missing data.

### Render comparison

Compared the official desktop and mobile reference images linked above to local offscreen Windows Compose renders at 820 × 580, 1024 × 640 and 1440 × 900, and to Android emulator captures at 1080 × 2400 and 900 × 1600 (360 × 640 dp). The example in the long graph is the 33-ply Opera Game, with synthetic player names for layout testing. The two hosts used different depth settings for those screenshots, so the evaluations are not an engine comparison.

- A narrow window wrapped Game Review onto two lines. Keeping one contextual action by the heading removed the wrap. Long names now have separate equal-width columns and the two accuracy numbers share a baseline.
- The first small phone layout put Start review below the visible graph. The revised header exposes it directly. Compact sizing reserves room for the coach, move controls and curve. The first and next move captures show the updated selected move and annotations. The rest of the score sheet scrolls.
- Screenshots of a mating blunder exposed an explanation that repeated the reply without its consequence. The coach now explicitly names immediate mate. The replay controls replace the normal navigation row during playback, avoiding two sets of Next buttons.
- Local inspection artifacts live in ignored build/ux/finalReview/windows, build/ux/graph/android and build/ux/refined/android. This comparison checks hierarchy and behavior, not pixel equality with Chess.com. It cannot establish equivalence of private classifiers.

## Verification results

Strict Luau analysis and both Gradle builds passed locally. Across the core, Android, lint-rule and desktop reports, 171 tests ran with zero failures, errors or skips. PMD, SpotBugs and Detekt reported zero findings. The separate offscreen Windows checks also exercised a completed match entering review, a graded Recall card opening its answer and a rejected Survival move alongside the unchanged 0/7 training target. Captures are in build/ux/integration/windows. The release APKs and Windows JAR contained identical features.zip bytes.

At depth 16 the final classifier reproduced the same 2/3 result above. The verified Rc2 continuation was Rd8+ Bf8 Nd7 Kg7 Rxf8 Rd2 Rd8, a net three-point material loss for Black in that line. For Rf1 the reply was Ne4. The alternative Nd6 attacked the rook on e8 and controlled e4. Those are observations from the local lines. The source articles supply the reference labels.
