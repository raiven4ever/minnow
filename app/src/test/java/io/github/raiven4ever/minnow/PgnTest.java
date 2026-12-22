package io.github.raiven4ever.minnow;

import static org.junit.Assert.*;
import static io.github.raiven4ever.minnow.TrainingTest.PGN;
import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;

public class PgnTest {
    @Test public void streamLimitIsInclusive() throws IOException {
        int limit = 512 * 1024;
        assertEquals(limit, PgnInput.readText(new ByteArrayInputStream(new byte[limit])).length());
        assertThrows(IOException.class, () -> PgnInput.readText(new ByteArrayInputStream(new byte[limit + 1])));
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
            assertInvalid(invalid);
    }

    private static void assertInvalid(String text) {
        assertThrows(IllegalArgumentException.class, () -> new Pgn(text));
    }
}
