package io.github.raiven4ever.minnow.session;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.engine.*;
import io.github.raiven4ever.minnow.review.Coach;
import java.io.IOException;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class TrainingCoachTest {
    private static final class Searches implements Analysis.Source {
        private int count;
        private final String reply;
        Searches(String reply) { this.reply = reply; }

        @Override public Stockfish.Search search(String position, Chess.Move only, Stockfish.Control control) {
            count++;
            return only == null ? new Stockfish.Search("e2e4", new Evaluation.Score(false, 25), "e2e4 e7e5")
                    : new Stockfish.Search(only.uci(), new Evaluation.Score(false, -350), only.uci() + " " + reply);
        }
        @Override public List<Chess.Move> predict(Chess board) { return List.of(); }
    }

    @Test public void observationsDoNotSearchOrChangeTheDecision() throws IOException {
        Chess board = new Chess();
        var source = new Searches("e7e5");
        var turn = new Analysis(board, source, 8);
        var move = board.resolve("f3");
        turn.submit(move);
        var decision = turn.grade();
        assertEquals(2, source.count);
        var report = TrainingCoach.afterDecision(board, turn, decision, move);
        assertEquals(Coach.Label.Blunder, report.label());
        assertEquals(decision, turn.grade());
        assertEquals(2, source.count);
    }

    @Test public void malformedContinuationCannotOverrideGrade() throws IOException {
        Chess board = new Chess();
        var source = new Searches("e7e1");
        var turn = new Analysis(board, source, 8);
        var move = board.resolve("f3");
        turn.submit(move);
        var decision = turn.grade();
        assertNull(TrainingCoach.afterDecision(board, turn, decision, move));
        assertEquals(decision, turn.grade());
    }

    @Test public void recallOnlyCallsAnEngineChoiceBestWithEvaluationEvidence() {
        Chess board = new Chess();
        var move = board.resolve("e4");
        assertEquals("", TrainingCoach.quality(board, move, false));
        assertEquals("Book", TrainingCoach.quality(board, move, true));
        assertTrue(TrainingCoach.recall(board, move, board.resolve("f3")).contains("e4"));
        assertFalse(TrainingCoach.recall(board, move, null).contains("f3"));
    }
}
