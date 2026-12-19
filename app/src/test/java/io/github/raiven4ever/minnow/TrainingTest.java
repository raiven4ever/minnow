package io.github.raiven4ever.minnow;

import static org.junit.Assert.*;
import static io.github.raiven4ever.minnow.Evaluation.Grade.*;

import org.junit.Test;
import java.util.Map;

public class TrainingTest {
    @Test public void survivalRequiresCompletedDepth18() throws Exception {
        String partial = "info depth 17 score cp 430 nodes 400000 pv c4c5\n"
                + "info depth 18 score cp 440 lowerbound nodes 500000 pv b3a2\n";
        String done = "bestmove b3a2\n";
        assertThrows(java.io.IOException.class, () -> Stockfish.result(new java.io.BufferedReader(
                new java.io.StringReader(partial + done)), null, Stockfish.Mode.SURVIVAL));
        String exact = "info depth 18 score cp 444 nodes 777369 pv b3a2 e8g8\n";
        assertEquals(cp(444), Stockfish.result(new java.io.BufferedReader(
                new java.io.StringReader(partial + exact + done)), null, Stockfish.Mode.SURVIVAL).score());
    }
    @Test public void cutoffChangesBestMove() throws Exception {
        Chess c = Chess.parse("r3k2r/1ppbp2p/3q1bp1/p7/2P2P2/1KNPQ3/1P2N1PP/3R1B1R w kq a6 0 20");
        String exact = "info depth 13 score cp 410 nodes 25782 pv c4c5 d6c6\n";
        String cutoff = "info depth 14 score cp 390 upperbound nodes 40040 pv b3a2 e8g8\nbestmove b3a2 ponder e8g8\n";
        Stockfish.Search result = Stockfish.result(new java.io.BufferedReader(
                new java.io.StringReader(exact + cutoff)), null, Stockfish.Mode.IMPORT);
        assertEquals(c.resolve("c5").uci(),result.move());
        assertEquals(cp(410),result.score());
        assertThrows(java.io.IOException.class, () -> Stockfish.result(
                new java.io.BufferedReader(new java.io.StringReader(cutoff)), null, Stockfish.Mode.IMPORT));
        assertThrows(java.io.IOException.class, () -> Stockfish.result(
                new java.io.BufferedReader(new java.io.StringReader(exact + cutoff)), c.resolve("Ka2"), Stockfish.Mode.IMPORT));
    }
    static final String PGN = "[White \"A\"]\n[Black \"Bee\"]\n\n1.f3?! {oops} e5 (1...c5 (2.d4)) 2.g4 $4 Qh4# 0-1";
    private static Evaluation.Score cp(int n) { return new Evaluation.Score(false,n); }
    private static Evaluation.Score mate(int n) { return new Evaluation.Score(true,n); }
    private static Evaluation eval(Chess c, String move, String best) {
        return Evaluation.judge(c.resolve(best),cp(100),c.resolve(move),cp(move.equals(best) ? 100 : -500));
    }

    @Test public void perft() { ChessTest.main(new String[0]); }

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

    @Test public void setupAndSpecialMoves() {
        String fen = "4k3/8/8/8/3pP3/8/8/4K3 b - e3 0 17";
        Pgn game = new Pgn("[White \"A\"] [Black \"B\"] [SetUp \"1\"] [FEN \""+fen+"\"] 17...dxe3 *");
        assertEquals(fen,game.positions.get(0).fen());
        assertEquals("4k3/8/8/8/8/4p3/8/4K3 w - - 0 18",game.positions.get(1).fen());
        Chess c = Chess.parse("r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 12 9");
        assertEquals("2kr3r/8/8/8/8/8/8/R3K2R w KQ - 13 10",c.play(c.resolve("O-O-O")).fen());
        c = Chess.parse("4k3/8/8/8/8/8/p7/4K3 b - - 0 19");
        assertEquals("a1=Q+",c.san(c.resolve("a1=Q")));
        assertEquals("a2a1n",c.resolve("a1=N").uci());
        assertEquals(4099,Maia.index(c.resolve("a1=N"),false));
    }

    @Test public void invalidGames() {
        for (String invalid : new String[]{"not PGN", PGN.replace("Qh4#", "Qa1"), PGN + PGN,
                PGN.replace("e5","("),PGN.replace("Bee\"]", "Bee\"] [FEN \"8/8/8/8/8/8/8/8 w - - 0 1\"]")})
            assertThrows(IllegalArgumentException.class, () -> new Pgn(invalid));
    }

    @Test public void judgement() {
        assertEquals(Excellent, Evaluation.ordinary(2));
        assertEquals(Good, Evaluation.ordinary(4.9999999));
        assertEquals(Inaccuracy, Evaluation.ordinary(5));
        assertEquals(Mistake, Evaluation.ordinary(10));
        assertEquals(Blunder, Evaluation.ordinary(15));
        Chess c = new Chess();
        Chess.Move a = c.resolve("d4"), b = c.resolve("e4");
        assertEquals(100,Evaluation.judge(a,cp(5),b,cp(20)).accuracy(),0);
        assertEquals(Excellent,Evaluation.judge(a,mate(1),b,mate(4)).grade());
        assertEquals(Inaccuracy,Evaluation.judge(a,mate(1),b,cp(1000)).grade());
        assertEquals(Mistake,Evaluation.judge(a,mate(1),b,cp(701)).grade());
        assertEquals(Blunder,Evaluation.judge(a,mate(1),b,mate(-1)).grade());
        assertEquals(Mistake,Evaluation.judge(a,cp(-999),b,mate(-1)).grade());
        assertEquals(Blunder,Evaluation.judge(a,cp(-700),b,mate(-1)).grade());
        assertEquals(cp(-2000).percent(),mate(-1).percent(),0);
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
        for (int i=0;i<2;i++) for (String token : new String[]{"Nf3","Nf6","Ng1","Ng8"})
            c = c.play(c.resolve(token));
        assertEquals("Draw by repetition",c.outcome());
    }

    @Test public void everyErrorStopsBeforeReply() {
        Chess c = Chess.parse("rnbqkbnr/pppp1ppp/8/4p3/8/5P2/PPPPP1PP/RNBQKBNR w KQkq e6 0 2");
        Chess.Move bad = c.resolve("g4"), best = c.resolve("e3");
        for (Evaluation.Grade grade : new Evaluation.Grade[]{Inaccuracy, Mistake, Blunder}) {
            Survival s = Survival.begin(4,c,100,7).submit(bad,
                    new Evaluation(best,cp(0),cp(-100),grade,75));
            assertEquals(Survival.Phase.REVIEW,s.phase());
            assertEquals("g4",s.attempted());
            assertEquals("e3",s.board().san(s.recommendation()));
            assertThrows(IllegalStateException.class, () -> s.submit(best,eval(c,"e3","e3")));
            assertSame(c,s.restart().board());
        }
    }

    @Test public void blackPerspectiveAndHistory() {
        Chess start = new Chess();
        Chess after = start.play(start.resolve("e4"));
        Chess.Move e5 = after.resolve("e5"), f6 = after.resolve("f6");
        Evaluation loss = Evaluation.judge(e5,cp(0),f6,cp(-300));
        assertEquals(Blunder,loss.grade());
        double delta = 50 - 100 / (1 + Math.exp(.00368208 * 300));
        assertEquals(103.1668100711649 * Math.exp(-.04354415386753951 * delta)
                - 3.166924740191411 + 1,loss.accuracy(),1e-8);
        assertEquals(Maia.index(start.resolve("e4"),true),Maia.index(e5,false));
        float[] tokens = Maia.encode(after);
        assertEquals(1,tokens[12*96],0); // initial white pawn on e2, padded history
        assertEquals(1,tokens[36*96+7*12+6],0); // e4 becomes opposing e5
        assertEquals(0,tokens[12*96+7*12+6],0);
    }

    @Test public void importFailureDoesNotReturnPartialQueue() {
        Pgn pgn = new Pgn(PGN);
        assertThrows(java.io.IOException.class, () -> pgn.extract(true, (c,m) -> {
            if (c.full == 2) throw new java.io.IOException("analysis stopped");
            return eval(c,"f3","e4");
        }, (i,n) -> {}));
    }
}
