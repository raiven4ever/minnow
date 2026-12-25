package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import org.junit.Test;

import static org.junit.Assert.*;

public class SearchResultTest {
    private static Evaluation.Score cp(int n) { return new Evaluation.Score(false, n); }

    @Test public void survivalRequiresCompletedDepth16() throws Exception {
        String partial = "info depth 15 score cp 430 nodes 400000 pv c4c5\n"
                + "info depth 16 score cp 440 lowerbound nodes 500000 pv b3a2\n";
        String done = "bestmove b3a2\n";
        assertThrows(java.io.IOException.class, () -> Stockfish.result(new java.io.BufferedReader(
                new java.io.StringReader(partial + done)), null, Stockfish.Mode.SURVIVAL));
        String exact = "info depth 16 score cp 444 nodes 777369 pv b3a2 e8g8\n";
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
        assertEquals("c4c5 d6c6", result.pv());
        assertThrows(java.io.IOException.class, () -> Stockfish.result(
                new java.io.BufferedReader(new java.io.StringReader(cutoff)), null, Stockfish.Mode.IMPORT));
        assertThrows(java.io.IOException.class, () -> Stockfish.result(
                new java.io.BufferedReader(new java.io.StringReader(exact + cutoff)), c.resolve("Ka2"), Stockfish.Mode.IMPORT));
    }

    @Test public void mateForBlackUsesDistanceAndSan() {
        Chess board = new Chess();
        for (String san : new String[]{"f3", "e5", "g4"}) board = board.play(board.resolve(san));
        Stockfish.Search result = new Stockfish.Search("d8h4", new Evaluation.Score(true, 1));
        assertEquals("Mate in 1 · 2... Qh4#", result.summary(board));
    }

    @Test public void readablePrincipalVariationFromEitherSide() {
        Chess board = new Chess();
        Stockfish.Search start = new Stockfish.Search("e2e4", cp(40), "e2e4 e7e5 g1f3 b8c6");
        assertEquals("+0.40 · 1. e4 e5 2. Nf3", start.summary(board));
        Chess after = board.play(board.resolve("e4"));
        assertEquals("-0.40 · 1... e5", new Stockfish.Search("e7e5", cp(40)).summary(after));
    }
}
