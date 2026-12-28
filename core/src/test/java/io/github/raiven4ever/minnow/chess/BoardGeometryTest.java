package io.github.raiven4ever.minnow.chess;

import static org.junit.Assert.*;
import org.junit.Test;

public class BoardGeometryTest {
    @Test public void rotatedSquaresRoundTripAtBothEdges() {
        for (boolean bottom : new boolean[]{true, false}) {
            for (int i = 0; i < 64; i++) {
                int at = BoardGeometry.display(i, bottom);
                assertEquals(i, BoardGeometry.hit(at % 8 * 10 + 5, at / 8 * 10 + 5, 80, bottom));
                assertEquals(i, BoardGeometry.index(Chess.square(i)));
            }
        }
        assertEquals(-1, BoardGeometry.hit(-1, 0, 80, true));
        assertEquals(-1, BoardGeometry.hit(80, 0, 80, false));
        assertEquals(-1, BoardGeometry.index("i3"));
        assertEquals(-1, BoardGeometry.index("a10"));
        assertEquals(17, BoardGeometry.snap(0, 17));
        assertEquals(48, BoardGeometry.snap(0, 49));
        assertEquals(17, BoardGeometry.snap(0, 25)); // Equidistant, lower index wins.
        assertEquals(-1, BoardGeometry.snap(42, -1));
    }

    @Test public void draftPlacementNeedsNoKings() {
        String empty = BoardGeometry.placement("8/8/8/8/8/8/8/8");
        assertEquals(".".repeat(63) + "Q", BoardGeometry.replace(empty, 63, "Q"));
        assertThrows(IllegalArgumentException.class, () -> BoardGeometry.replace(empty, 64, "Q"));
        assertThrows(IllegalArgumentException.class, () -> BoardGeometry.replace(empty, 0, "!"));
    }

    private static BoardMotion path(String fen, String uci) {
        var chess = Chess.parse(fen);
        var move = chess.legal().stream().filter(m -> m.uci().equals(uci)).findFirst().orElseThrow();
        var next = chess.play(move);
        assertNull(BoardMotion.plan(next.getBoard(), next.getBoard(), move));
        return BoardMotion.plan(chess.getBoard(), next.getBoard(), move);
    }

    @Test public void transitionsFollowLegalPositions() {
        assertEquals(new BoardMotion(60, 62, -1, 63, 61), path("4k3/8/8/8/8/8/8/4K2R w K - 0 1", "e1g1"));
        assertEquals(new BoardMotion(61, 62, -1, 62, 61), path("4k3/8/8/8/8/8/8/5KR1 w G - 0 1", "f1g1"));
        assertEquals(27, path("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 2", "e5d6").victim());
        assertEquals(0, path("4k3/P7/8/8/8/8/8/4K3 w - - 0 1", "a7a8n").to());
    }
}
