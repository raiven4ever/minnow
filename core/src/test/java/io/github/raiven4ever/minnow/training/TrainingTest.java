package io.github.raiven4ever.minnow.training;

import io.github.raiven4ever.minnow.chess.Chess;
import io.github.raiven4ever.minnow.chess.Pgn;
import io.github.raiven4ever.minnow.engine.Evaluation;
import io.github.raiven4ever.minnow.engine.Stockfish;
import java.util.Map;
import java.util.EnumSet;
import org.junit.Test;

import static io.github.raiven4ever.minnow.chess.PgnTest.PGN;
import static io.github.raiven4ever.minnow.engine.Evaluation.Grade.*;
import static org.junit.Assert.*;

public class TrainingTest {
    private static Evaluation.Score cp(int n) { return new Evaluation.Score(false,n); }
    private static Evaluation eval(Chess c, String move, String best) {
        return Evaluation.judge(c.resolve(best),cp(100),c.resolve(move),cp(move.equals(best) ? 100 : -500));
    }

    @Test public void importOnlyUser() throws Exception {
        Pgn game = new Pgn(PGN);
        Map<Integer,Evaluation> found = Exercises.analyze(game, true,(c,m) -> {
            assertTrue(c.isWhiteToMove());
            return eval(c, c.san(m), c.getFullmoveNumber() == 1 ? "f3" : "e3");
        }, (i,n) -> assertEquals(2,n));
        assertEquals(2,found.size());
        assertEquals(Best,found.get(0).grade());
        assertEquals(EnumSet.of(Mistake, Blunder), Exercises.DEFAULT_GRADES);
        assertEquals(Blunder,found.get(2).grade());
        assertTrue(game.getPositions().get(2).fen().endsWith(" w KQkq e6 0 2"));
        assertEquals(2, Exercises.analyze(game, false,(c,m) -> {
            assertFalse(c.isWhiteToMove());
            return eval(c,c.san(m),c.san(m));
        }, (i,n) -> {}).size());
        assertEquals("Black wins by checkmate",game.getPositions().get(4).outcome());
    }

    @Test public void reviewAndRestart() {
        Chess start = new Pgn(PGN).getPositions().get(2);
        assertEquals(7, Survival.target(100));
        assertEquals(1, Survival.target(10));
        assertEquals(69, Survival.target(1000));
        Survival s = Survival.begin(1,start,100,7);
        Survival failed = s.submit(start.resolve("g4"), eval(start,"g4","e3"));
        assertEquals(91,failed.window(),0);
        assertThrows(IllegalStateException.class, () -> failed.reply(start.resolve("g4")));
        s = s.submit(start.resolve("e3"),eval(start,"e3","e3"));
        assertEquals(101,s.window(),0);
        assertEquals(1,s.streak());
        assertEquals(Survival.Phase.OPPONENT,s.phase());
        s = s.reply(s.board().resolve("d5"));
        Chess before = s.board();
        s = s.submit(before.resolve("g4"),eval(before,"g4","d4"));
        assertEquals(Survival.Phase.REVIEW,s.phase());
        assertSame(before,s.board());
        assertEquals(91.9,s.window(),.0001);
        s = s.restart();
        assertSame(start,s.board());
        assertTrue(Stockfish.position(s.board()).endsWith(" moves f2f3 e7e5"));
        assertEquals(7,s.target());
        assertEquals(0,s.streak());
        assertEquals(91.9,s.window(),.0001);
    }

    @Test public void completion() {
        Chess root = new Pgn(PGN).getPositions().get(3);
        Survival s = Survival.begin(1,root,100,7).submit(root.resolve("Qh4"),eval(root,"Qh4","Qh4"));
        assertEquals(Survival.Phase.COMPLETE,s.phase());
        assertEquals("Black wins by checkmate",s.outcome());
        s = Survival.begin(2,root,10,1).submit(root.resolve("d5"),eval(root,"d5","d5"));
        assertEquals("Target reached",s.outcome());
        Chess c = new Chess();
        String[] cycle = {"Nf3","Nf6","Ng1","Ng8"};
        for (int i=0;i<2;i++) for (String token : cycle)
            c = c.play(c.resolve(token));
        assertEquals("Draw by repetition",c.outcome());
    }

    @Test public void everyErrorStopsBeforeReply() {
        Chess c = Chess.parse("rnbqkbnr/pppp1ppp/8/4p3/8/5P2/PPPPP1PP/RNBQKBNR w KQkq e6 0 2");
        Chess.Move bad = c.resolve("g4"), best = c.resolve("e3");
        for (Evaluation.Grade grade : new Evaluation.Grade[]{Inaccuracy, Mistake, Blunder}) {
            Survival s = Survival.begin(4,c,100,7).submit(bad,
                    rejected(best, grade));
            assertEquals(Survival.Phase.REVIEW,s.phase());
            assertEquals("g4",s.attempted());
            assertEquals("e3",s.board().san(s.recommendation()));
            assertThrows(IllegalStateException.class, () -> s.submit(best,eval(c,"e3","e3")));
            assertSame(c,s.restart().board());
        }
    }

    private static Evaluation rejected(Chess.Move best, Evaluation.Grade grade) {
        return new Evaluation(best,cp(0),cp(-100),grade,75);
    }

    @Test public void importFailureDoesNotReturnPartialQueue() {
        Pgn pgn = new Pgn(PGN);
        int firstTurn = pgn.getPositions().get(0).getFullmoveNumber();
        assertThrows(java.io.IOException.class, () -> Exercises.analyze(pgn, true, (c,m) -> {
            if (c.getFullmoveNumber() != firstTurn) throw new java.io.IOException("analysis stopped");
            return eval(c,"f3","e4");
        }, (i,n) -> {}));
    }
}
