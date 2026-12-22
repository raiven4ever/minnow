package io.github.raiven4ever.minnow;

import static org.junit.Assert.*;
import static io.github.raiven4ever.minnow.Evaluation.Grade.*;

import org.junit.Test;
import java.util.Map;

public class TrainingTest {
    static final String PGN = "[White \"A\"]\n[Black \"Bee\"]\n\n1.f3?! {oops} e5 (1...c5 (2.d4)) 2.g4 $4 Qh4# 0-1";
    private static Evaluation.Score cp(int n) { return new Evaluation.Score(false,n); }
    private static Evaluation eval(Chess c, String move, String best) {
        return Evaluation.judge(c.resolve(best),cp(100),c.resolve(move),cp(move.equals(best) ? 100 : -500));
    }


    @Test public void importOnlyUser() throws Exception {
        Pgn game = new Pgn(PGN);
        assertEquals(Boolean.FALSE,game.identify("bEE"));
        assertNull(game.identify("unknown"));
        assertEquals("0-1",game.result);
        assertEquals(game.key(true), new Pgn(PGN.replace("{oops}", "")).key(true));
        assertNotEquals(game.key(true),game.key(false));
        Map<Integer,Evaluation> found = game.extract(true,(c,m) -> {
            assertTrue(c.white);
            return eval(c, c.san(m), c.full == 1 ? "f3" : "e3");
        }, (i,n) -> assertEquals(2,n));
        assertEquals(1,found.size());
        assertEquals(Blunder,found.get(2).grade());
        assertTrue(game.positions.get(2).fen().endsWith(" w KQkq e6 0 2"));
        assertTrue(game.extract(false,(c,m) -> {
            assertFalse(c.white);
            return eval(c,c.san(m),c.san(m));
        }, (i,n) -> {}).isEmpty());
        assertEquals("Black wins by checkmate",game.positions.get(4).outcome());
    }

    @Test public void reviewAndRestart() {
        Chess start = new Pgn(PGN).positions.get(2);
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
        Chess root = new Pgn(PGN).positions.get(3);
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
        int firstTurn = pgn.positions.get(0).full;
        assertThrows(java.io.IOException.class, () -> pgn.extract(true, (c,m) -> {
            if (c.full != firstTurn) throw new java.io.IOException("analysis stopped");
            return eval(c,"f3","e4");
        }, (i,n) -> {}));
    }
}
