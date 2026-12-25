package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import org.junit.Test;

import static org.junit.Assert.*;

public class AnalysisTest {
    private static final String ROOT = "best", PREDICTION = "predict", EARLY = "d2d4", LATE = "a2a3";
    private final Chess board = new Chess();
    private final Chess.Move best = board.resolve("e4");
    private final Chess.Move early = board.resolve("d4");
    private final Chess.Move late = board.resolve("a3");
    private final List<String> calls = new ArrayList<>();
    private final Fake fake = new Fake();
    private final Analysis turn = new Analysis(board, fake, Stockfish.SURVIVAL_DEPTH);

    private class Fake implements Analysis.Source {
        Consumer<Chess.Move> during;
        SearchLimit expected = new SearchLimit(SearchLimit.Kind.DEPTH, 16);
        boolean failPrediction;
        int failures;

        @Override public Stockfish.Search search(String root, Chess.Move move, Stockfish.Control control)
                throws IOException {
            assertEquals(Stockfish.position(board), root);
            assertEquals(expected, control.limit);
            calls.add(move == null ? ROOT : move.uci());
            if (failures > 0) {
                failures--;
                throw new IOException("engine terminated");
            }
            if (during != null) during.accept(move);
            control.check();
            return new Stockfish.Search((move == null ? best : move).uci(),
                    new Evaluation.Score(false, move == null ? 50 : -150));
        }

        @Override public List<Chess.Move> predict(Chess c) throws IOException {
            assertSame(board, c);
            calls.add(PREDICTION);
            if (failPrediction) throw new IOException("no model");
            return Arrays.asList(early, best, late);
        }
    }

    @Test public void bestAndRankedScoresAreReused() throws Exception {
        verifyReuse(best);
        verifyReuse(early);
    }

    private void verifyReuse(Chess.Move move) throws Exception {
        calls.clear();
        Analysis a = new Analysis(board, fake, 16);
        a.start(Runnable::run, Runnable::run);
        assertTrue(a.submit(move));
        Evaluation.Score optimal = new Evaluation.Score(false, 50);
        assertEquals(Evaluation.judge(best, optimal, move,
                move.equals(best) ? optimal : new Evaluation.Score(false, -150)), a.grade());
        assertEquals(Arrays.asList(ROOT, PREDICTION, EARLY, LATE), calls);
    }

    @Test public void unexpectedMoveInterruptsAndTakesPriority() throws Exception {
        fake.expected = new SearchLimit(SearchLimit.Kind.NODES, 25000);
        Analysis custom = new Analysis(board, fake, fake.expected);
        Chess.Move surprise = board.resolve("b3");
        fake.during = m -> {
            if (early.equals(m)) assertFalse(custom.submit(surprise));
        };
        custom.start(Runnable::run, Runnable::run);
        assertEquals(-150, custom.grade().played().value());
        assertEquals(Arrays.asList(ROOT, PREDICTION, EARLY, "b2b3"), calls);
    }

    @Test public void matchingSearchContinues() throws Exception {
        fake.during = m -> {
            if (early.equals(m)) assertFalse(turn.submit(early));
        };
        turn.start(Runnable::run, Runnable::run);
        assertEquals(-150, turn.grade().played().value());
        assertEquals(Arrays.asList(ROOT, PREDICTION, EARLY), calls);
    }

    @Test public void rootFinishesBeforeRequiredSearch() throws Exception {
        fake.during = m -> {
            if (m == null) assertFalse(turn.submit(late));
        };
        turn.start(Runnable::run, Runnable::run);
        assertEquals(best, turn.grade().best());
        assertEquals(Arrays.asList(ROOT, LATE), calls);
    }

    @Test public void stalePredictionCannotQueueSearchesOrGrade() {
        Queue<Runnable> queued = new ArrayDeque<>();
        turn.start(Runnable::run, queued::add);
        assertTrue(turn.submit(best));
        turn.cancel();
        queued.remove().run();
        assertThrows(CancellationException.class, turn::grade);
        assertEquals(Collections.singletonList(ROOT), calls);
    }

    @Test public void slowPredictionDoesNotBlockSubmission() throws Exception {
        Queue<Runnable> prediction = new ArrayDeque<>();
        turn.start(Runnable::run, prediction::add);
        turn.submit(late);
        assertEquals(best, turn.grade().best());
        prediction.remove().run();
        assertEquals(Arrays.asList(ROOT, LATE), calls);
    }

    @Test public void predictorFailureLeavesStockfishAvailable() throws Exception {
        fake.failPrediction = true;
        turn.start(Runnable::run, Runnable::run);
        turn.submit(late);
        assertEquals(best, turn.grade().best());
        assertEquals(Arrays.asList(ROOT, PREDICTION, LATE), calls);
    }

    @Test public void engineFailureDoesNotGradeAndCanRetry() throws Exception {
        fake.failures = 2;
        turn.start(Runnable::run, Runnable::run);
        turn.submit(early);
        assertThrows(IOException.class, turn::grade);
        assertEquals(best, turn.grade().best());
        assertEquals(Arrays.asList(ROOT, ROOT, ROOT, EARLY), calls);
    }

    @Test public void predictionsOnlyRankLegalMovesForSideToMove() {
        Chess black = board.play(best);
        Chess.Move expected = black.resolve("c5");
        float[] logits = new float[4352];
        logits[0] = 999;
        logits[Maia.index(expected, false)] = 12;
        List<Chess.Move> ranked = Maia.ranked(black, logits);
        assertEquals(expected, ranked.get(0));
        assertEquals(new HashSet<>(black.legal()), new HashSet<>(ranked));
    }
}
