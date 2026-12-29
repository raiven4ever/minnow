package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.GamePhase;
import io.github.raiven4ever.minnow.engine.Evaluation;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhasePracticeTest {
    private static final String TRANSITION = "r1b1kb1r/8/8/8/8/8/8/R3KB1R w - - 0 1";

    private static Survival start(Chess board, boolean white, GamePhase objective) {
        return Survival.begin(-2, board, 100, 1, new Survival.Practice(white, Survival.Color.RANDOM, objective, 0));
    }

    private static Survival play(Survival game, String move, Evaluation.Grade grade) {
        var best = game.board().legal().get(0);
        return game.submit(game.board().resolve(move), new Evaluation(best, null, null, grade, 50));
    }

    @Test public void playerAndOpponentTransitions() {
        Chess board = Chess.parse(TRANSITION);
        Survival white = start(board, true, GamePhase.MIDDLEGAME);
        assertEquals("Endgame reached", play(white, "a1a8", Evaluation.Grade.Good).outcome());
        Survival black = start(board, false, GamePhase.MIDDLEGAME);
        assertEquals(Survival.Phase.OPPONENT, black.phase());
        assertEquals("Endgame reached", black.reply(board.resolve("a1a8")).outcome());
        var failed = play(white, "a1a8", Evaluation.Grade.Mistake);
        assertEquals(Survival.Phase.REVIEW, failed.phase());
        assertSame(board, failed.board());
        assertEquals(white.practice(), failed.restart().practice());
        assertNull(failed.outcome());
    }

    @Test public void ignoresGlobalTargetButHonorsMate() {
        var game = start(new Chess(), false, GamePhase.OPENING);
        game = game.reply(game.board().resolve("f3"));
        game = play(game, "e5", Evaluation.Grade.Best);
        assertNull(game.outcome());
        assertEquals(100, game.window(), 0);
        game = game.reply(game.board().resolve("g4"));
        assertEquals("Black wins by checkmate", play(game, "Qh4", Evaluation.Grade.Best).outcome());
    }

    @Test public void endgameRequiresWinOrDraw() {
        var draw = start(Chess.parse("7k/8/8/8/8/8/8/R3K3 w - - 99 51"), true, GamePhase.ENDGAME);
        var completed = play(draw, "a1a2", Evaluation.Grade.Best);
        assertTrue(completed.succeeded());
        assertTrue(completed.outcome().contains("fifty"));
        var losing = start(Chess.parse("7k/5K2/6Q1/8/8/8/8/8 w - - 0 1"), false, GamePhase.ENDGAME);
        var lost = losing.reply(losing.board().resolve("Qg7#"));
        assertEquals(Survival.Phase.COMPLETE, lost.phase());
        assertFalse(lost.succeeded());
    }

    @Test public void customDoesNotAdapt() {
        var custom = new Survival.Practice(true, Survival.Color.WHITE, null, 1);
        var game = Survival.begin(1, new Chess(), 100, 7, custom);
        var retry = play(game, "e4", Evaluation.Grade.Blunder).restart();
        assertEquals(100, retry.window(), 0);
        assertEquals("Target reached", play(retry, "e4", Evaluation.Grade.Best).outcome());
    }
}
