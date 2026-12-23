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
        assertThrows(java.io.IOException.class, () -> Stockfish.result(
                new java.io.BufferedReader(new java.io.StringReader(cutoff)), null, Stockfish.Mode.IMPORT));
        assertThrows(java.io.IOException.class, () -> Stockfish.result(
                new java.io.BufferedReader(new java.io.StringReader(exact + cutoff)), c.resolve("Ka2"), Stockfish.Mode.IMPORT));
    }
}
