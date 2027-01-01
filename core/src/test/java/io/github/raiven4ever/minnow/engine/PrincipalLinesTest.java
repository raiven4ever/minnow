package io.github.raiven4ever.minnow.engine;

import io.github.raiven4ever.minnow.chess.Chess;
import java.io.*;
import java.util.concurrent.CancellationException;
import org.junit.Test;
import static org.junit.Assert.*;

public class PrincipalLinesTest {
    private static final String FIRST = "info depth 8 seldepth 12 multipv 1 score cp 20 nodes 300 pv e2e4 e7e5\n";
    private static final String SECOND = "info depth 8 seldepth 12 multipv 2 score cp 15 nodes 430 pv d2d4 d7d5\n";
    private static final String END = "bestmove e2e4\n";

    private static PrincipalLines read(String text, Stockfish.Control token) throws IOException {
        try (var source = new BufferedReader(new StringReader(text))) {
            return PrincipalLines.read(source, 2, token);
        }
    }

    @Test public void keepsLastCompleteIteration() throws IOException {
        var lines = read(FIRST + SECOND + FIRST.replace("depth 8", "depth 9") + SECOND + END, Stockfish.Control.study(9));
        assertEquals(8, lines.depth());
        assertEquals(2, lines.moves(new Chess(), 1).size());
        assertEquals("e2e4", lines.best().move());
        assertEquals(15, lines.lines().get(1).score().value());
    }

    @Test public void rejectsIncompleteOrCancelledEvidence() {
        assertThrows(IOException.class, () -> read(FIRST + SECOND.replace("nodes", "upperbound nodes") + END, Stockfish.Control.study(8)));
        assertThrows(IOException.class, () -> read(FIRST + SECOND.replace("d2d4", "e2e4") + END, Stockfish.Control.study(8)));
        assertThrows(IOException.class, () -> read(FIRST + SECOND, Stockfish.Control.study(8)));
        var token = Stockfish.Control.study(8);
        token.cancel();
        assertThrows(CancellationException.class, () -> read(FIRST + SECOND + END, token));
    }

    @Test public void validatesEntireLine() throws IOException {
        var lines = read(FIRST.replace("e7e5", "e7e1") + SECOND + END, Stockfish.Control.study(8));
        assertThrows(IllegalArgumentException.class, () -> lines.moves(new Chess(), 0));
    }
}
