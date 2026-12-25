package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation;
import org.junit.Test;

import static io.github.raiven4ever.minnow.chess.PgnTest.PGN;
import static org.junit.Assert.*;

public class AnalysisSessionTest {
    @Test public void navigateBranchAndRejoinRecordedMove() {
        Pgn game = new Pgn(PGN);
        AnalysisSession session = new AnalysisSession(game);
        session.previous();
        assertEquals(0, session.getIndex());
        session.last();
        session.next();
        assertEquals(4, session.getIndex());
        assertEquals("1. f3 e5 2. g4 Qh4#", session.notation());
        session.first();
        session.next();
        session.play(session.getPosition().resolve("e5"));
        assertEquals(4, session.getLastIndex());
        assertEquals("", session.getReturnLabel());
        session.play(session.getPosition().resolve("e3"));
        assertEquals("1. f3 e5 2. e3", session.notation());
        assertEquals(3, session.getLastIndex());
        assertEquals("Return to g4", session.getReturnLabel());
        session.play(session.getPosition().resolve("d5"));
        session.restore();
        assertSame(game.getPositions().get(3), session.getPosition());
        session.next();
        assertSame(game.getPositions().get(4), session.getPosition());
        assertEquals(PGN, game.raw);
    }

    @Test public void blunderDetourPreservesReviewAndMoveHistory() {
        Chess board = new Pgn(PGN).getPositions().get(2);
        Chess.Move move = board.resolve("g4");
        Survival start = Survival.begin(5, board, 100, 7);
        assertThrows(IllegalStateException.class, () -> AnalysisSession.fromBlunder(start));
        Survival review = start.submit(move, new Evaluation(board.resolve("e3"),
                new Evaluation.Score(false, -30), new Evaluation.Score(true, -1),
                Evaluation.Grade.Blunder, 14.8));
        AnalysisSession session = AnalysisSession.fromBlunder(review);
        assertFalse(session.getPosition().isWhiteToMove());
        assertEquals(move, session.getPosition().getLastMove());
        session.play(session.getPosition().resolve("Qh4"));
        assertEquals("Black wins by checkmate", session.getPosition().outcome());
        session.previous();
        session.previous();
        assertSame(board, session.getPosition());
        session.play(board.resolve("e3"));
        session.restore();
        assertEquals("1. f3 e5 2. g4", session.notation());
        assertEquals("g4", review.attempted());
        assertSame(board, review.board());
        assertEquals(91, review.window(), 0);
    }

    @Test public void replaySourceMoveRecoversFutureAfterReplacingVariation() {
        Pgn game = new Pgn(PGN);
        AnalysisSession session = new AnalysisSession(game);
        session.next();
        session.next();
        session.play(session.getPosition().resolve("e3"));
        session.play(session.getPosition().resolve("d5"));
        session.previous();
        session.play(session.getPosition().resolve("d6"));
        assertEquals("1. f3 e5 2. e3 d6", session.notation());
        session.previous();
        session.previous();
        session.play(session.getPosition().resolve("g4"));
        assertEquals("", session.getReturnLabel());
        session.last();
        assertSame(game.getPositions().get(4), session.getPosition());
    }

    @Test public void switchRestoresVariationAndEnPassant() {
        Chess root = Chess.parse("4k3/8/8/8/3pP3/8/8/4K3 b - e3 0 17");
        AnalysisSession session = new AnalysisSession(root);
        session.switchTurn();
        assertEquals("4k3/8/8/8/3pP3/8/8/4K3 w - - 0 17", session.getPosition().fen());
        assertEquals("", session.notation());
        session.play(session.getPosition().resolve("e5"));
        session.restore();
        assertSame(root, session.getPosition());
        session.play(root.resolve("dxe3"));
        assertEquals("17... dxe3", session.notation());
        Chess after = session.getPosition();
        session.switchTurn();
        session.restore();
        assertSame(after, session.getPosition());
        session.restore();
        assertSame(root, session.getPosition());
    }

    @Test public void invalidActionsPreserveCursor() {
        Chess checked = Chess.parse("k7/8/8/8/8/8/8/r3K3 w - - 0 1");
        AnalysisSession session = new AnalysisSession(checked);
        assertThrows(IllegalStateException.class, session::switchTurn);
        assertThrows(IllegalArgumentException.class, () -> session.play(new Chess.Move(0, 1, '.')));
        assertEquals("", session.getReturnLabel());
        assertSame(checked, session.getPosition());
    }
}
