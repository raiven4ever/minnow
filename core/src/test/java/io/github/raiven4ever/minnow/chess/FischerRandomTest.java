package io.github.raiven4ever.minnow.chess;

import static org.junit.Assert.*;
import java.util.Random;
import org.junit.Test;

public class FischerRandomTest {
    @Test public void startsHaveOppositeBishopsAndKingBetweenRooks() {
        Random random = new Random(119);
        for (int i = 0; i < 960; i++) {
            Chess c = FischerRandom.start(random);
            String rank = c.board.substring(56);
            assertNotEquals(rank.indexOf('B') % 2, rank.lastIndexOf('B') % 2);
            assertTrue(rank.indexOf('R') < rank.indexOf('K'));
            assertTrue(rank.lastIndexOf('R') > rank.indexOf('K'));
            assertEquals(c.fen(), Chess.parse(c.fen()).fen());
        }
    }

    @Test public void kingCanStayOrSwapWithRook() {
        for (String rank : new String[]{"6KR","5KR1","4KR2"}) {
            Chess board = Chess.parse("k7/8/8/8/8/8/8/" + rank + " w " + right(rank) + " - 8 1");
            Chess next = board.play(board.resolve("O-O"));
            assertEquals("k7/8/8/8/8/8/8/5RK1 b - - 9 1", next.fen());
        }
    }

    private static String right(String rank) {
        return rank.endsWith("R") ? "H" : rank.endsWith("1") ? "G" : "F";
    }

    @Test public void pinAndTransitBlockCastling() {
        Chess pinned = Chess.parse("7k/8/8/8/8/8/8/rR2K3 w B - 0 1");
        assertThrows(IllegalArgumentException.class, () -> pinned.resolve("O-O-O"));
        Chess transit = Chess.parse("k4r2/8/8/8/8/8/8/3K3R w H - 0 1");
        assertThrows(IllegalArgumentException.class, () -> transit.resolve("O-O"));
    }

    @Test public void draftCanBeIncompleteAndFlipped() {
        BoardDraft draft = new BoardDraft();
        draft.clear();
        assertThrows(IllegalArgumentException.class, draft::validate);
        draft.select('K');
        draft.tap(60);
        draft.select('k');
        draft.tap(4);
        draft.flip();
        draft.turn();
        assertFalse(draft.view().bottom());
        assertEquals("4k3/8/8/8/8/8/8/4K3 b - - 0 1", draft.validate().fen());
    }
}
