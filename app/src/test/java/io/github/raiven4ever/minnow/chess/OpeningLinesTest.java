package io.github.raiven4ever.minnow.chess;

import org.junit.Test;
import static org.junit.Assert.*;

public class OpeningLinesTest {
    @Test public void nestedBranchesStartBeforeAnnotatedMoveAndKeepTheirIdentity() {
        String header = "[White \"A\"]\n[Black \"B\"]\n";
        String game = "1.e4 e5 (1...c5 2.Nf3 (2.Nc3) d6) (1...bad) 2.Nf3 *";
        var lines = new OpeningLines(new Pgn(header + game)).getLines();
        assertEquals(3, lines.size());
        assertEquals("e2e4 c7c5 b1c3", lines.get(1).key());
        assertEquals("e2e4 c7c5 g1f3 d7d6", lines.get(2).key());
        assertEquals(5, lines.get(2).boards().size());
        assertEquals("e7e5", lines.get(0).boards().get(2).last.uci());
        assertEquals(lines.get(2).key(), new OpeningLines(new Pgn(header +
                game.replace("e5", "e5 {note} (1...d5)"))).getLines().get(3).key());
    }
}
